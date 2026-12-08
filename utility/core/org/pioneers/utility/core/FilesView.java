package org.pioneers.utility.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Picks one of the pictures (or panorama folders) in a folder of ours; files dropped on the screen are added to it. */
public final class FilesView extends UiView {
    private static final int ROW = 24;
    private final Game game;
    private final String title, folder;
    private final Supplier<String> current;
    private final Consumer<String> pick;
    /** true for folders holding panorama_0.png to panorama_5.png */
    private final boolean panoramas;
    private List<String> names = new ArrayList<>();
    private int scroll;
    private float left, width, height;
    private String note = "";
    private long listed;

    public FilesView(Game game, String title, String folder, boolean panoramas, Supplier<String> current,
            Consumer<String> pick) {
        this.game = game;
        this.title = title;
        this.folder = folder;
        this.panoramas = panoramas;
        this.current = current;
        this.pick = pick;
        // files may have been replaced since they were last read
        ImageStore.clear();
        try {
            Files.createDirectories(Config.dir.resolve(folder));
        } catch (IOException e) {
            note = e.toString();
        }
        list();
    }

    private void list() {
        listed = System.currentTimeMillis();
        try (Stream<Path> files = Files.list(Config.dir.resolve(folder))) {
            names = files.filter(f -> panoramas ? Files.isRegularFile(f.resolve("panorama_0.png"))
                    : Files.isRegularFile(f) && ImageStore.isImage(f))
                    .map(f -> f.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            names = List.of();
        }
    }

    private int rows() {
        return Math.max(1, (int) ((height - 62) / ROW));
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        if (System.currentTimeMillis() - listed > 1000) list();
        width = Math.min(c.width() - 12, 300);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        c.fill(left - 4, 4, left + width + 4, height + 8, 0xD0101218);
        c.text(title, left + 2, 11, 0xFFFFD45A);
        String help = panoramas ? "Folders with panorama_0.png to panorama_5.png" : "Drop PNG, JPG or GIF files here";
        c.text(note.isEmpty() ? help : note, left + 2, 23, note.isEmpty() ? 0xFF9AA4B8 : 0xFFFF6060);
        for (int i = 0; i < rows() && i + scroll < names.size(); i++) {
            String name = names.get(i + scroll);
            float y = 36 + i * ROW;
            c.fill(left, y, left + width, y + ROW - 2,
                    name.equals(current.get()) ? 0xFF46506A : inside(mx, my, left, y, width, ROW - 2) ? 0x60FFFFFF : 0x18FFFFFF);
            Path file = Config.dir.resolve(folder).resolve(name);
            ImageStore.Loaded thumb = ImageStore.get(folder + "/" + name + "#thumb",
                    panoramas ? file.resolve("panorama_0.png") : file, 32);
            if (thumb != null) {
                float scale = 20f / Math.max(thumb.animation().width(), thumb.animation().height());
                c.image(thumb.frame(false), left + 2, y + 1, thumb.animation().width() * scale,
                        thumb.animation().height() * scale, 0, 0, 1, 1);
            }
            c.text(name, left + 28, y + 7, 0xFFFFFFFF);
        }
        if (names.isEmpty()) c.text("Nothing here yet.", left + 4, 42, 0xFFFFFFFF);
        button(c, left, height - 12, width / 2 - 2, 16, "Open folder", mx, my);
        button(c, left + width / 2 + 2, height - 12, width / 2 - 2, 16, "Esc: back", mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        if (inside(mx, my, left, height - 12, width / 2 - 2, 16)) {
            game.openFolder(Config.dir.resolve(folder));
            return true;
        }
        for (int i = 0; i < rows() && i + scroll < names.size(); i++) {
            if (inside(mx, my, left, 36 + i * ROW, width, ROW - 2)) {
                pick.accept(names.get(i + scroll));
                game.back();
                return true;
            }
        }
        return false;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        scroll = Math.max(0, Math.min(Math.max(0, names.size() - rows()), scroll - (int) Math.signum(amount)));
    }

    @Override
    public void dropped(List<Path> files) {
        note = "";
        for (Path file : files) {
            try {
                if (panoramas && Files.isDirectory(file) && Files.isRegularFile(file.resolve("panorama_0.png"))) {
                    Path to = Config.dir.resolve(folder).resolve(file.getFileName().toString());
                    Files.createDirectories(to);
                    for (int i = 0; i < 6; i++) {
                        Files.copy(file.resolve("panorama_" + i + ".png"), to.resolve("panorama_" + i + ".png"),
                                StandardCopyOption.REPLACE_EXISTING);
                    }
                } else if (!panoramas && Files.isRegularFile(file) && ImageStore.isImage(file)) {
                    Files.copy(file, Config.dir.resolve(folder).resolve(file.getFileName().toString()),
                            StandardCopyOption.REPLACE_EXISTING);
                } else {
                    note = "Cannot add " + file.getFileName();
                }
            } catch (IOException e) {
                note = "Cannot add " + file.getFileName();
            }
        }
        ImageStore.clear();
        list();
    }
}
