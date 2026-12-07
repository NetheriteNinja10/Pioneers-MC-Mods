package org.pioneers.utility.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/** Pick an image from the banner folder (or drop one on the window) and choose which part goes on the shield. */
public final class CropView extends UiView {
    /** width / height of the shield's banner area (10 x 20 shield pixels) */
    private static final float ASPECT = 0.5f;
    private final Game game;
    private float imageX, imageY, imageW, imageH;

    public CropView(Game game) {
        this.game = game;
        game.reloadBanner();
    }

    private static Path folder() {
        return Config.dir.resolve("banners");
    }

    private static List<String> files() {
        try (Stream<Path> list = Files.list(folder())) {
            return list.map(p -> p.getFileName().toString())
                    .filter(n -> n.toLowerCase().matches(".*\\.(png|jpe?g|gif)")).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private void select(String name) {
        Config.Banner b = Config.data.banner;
        b.file = name;
        b.enabled = true;
        game.reloadBanner();
        int[] size = game.bannerSize();
        if (size[0] > 0) fit(size[0] / (float) size[1]);
    }

    /** the largest centred crop with the shield's shape */
    private static void fit(float imageAspect) {
        Config.Banner b = Config.data.banner;
        b.w = Math.min(1, ASPECT / imageAspect);
        b.h = Math.min(1, imageAspect / ASPECT);
        b.x = (1 - b.w) / 2;
        b.y = (1 - b.h) / 2;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        c.fill(4, 4, c.width() - 4, c.height() - 4, 0xE0101218);
        c.text("Shield image - drag to move the box, scroll to resize, drop a file to import", 10, 10, 0xFFFFD45A);
        Config.Banner b = Config.data.banner;
        float y = 26;
        for (String name : files()) {
            button(c, 10, y, 110, 14, name.length() > 18 ? name.substring(0, 17) + "~" : name, mx, my);
            if (name.equals(b.file)) c.fill(7, y, 9, y + 14, 0xFF55FF55);
            y += 16;
            if (y > c.height() - 40) break;
        }
        button(c, 10, c.height() - 24, 110, 16, "Remove image", mx, my);
        List<String> frames = game.bannerFrames();
        if (frames.isEmpty()) {
            imageW = 0;
            c.text("No image selected", 140, 40, 0xFFB0B0B0);
            return;
        }
        int[] size = game.bannerSize();
        float maxW = c.width() - 220, maxH = c.height() - 40;
        float scale = Math.min(maxW / size[0], maxH / size[1]);
        imageW = size[0] * scale;
        imageH = size[1] * scale;
        imageX = 130 + (maxW - imageW) / 2;
        imageY = 26 + (maxH - imageH) / 2;
        String frame = frames.get(0);
        c.image(frame, imageX, imageY, imageW, imageH, 0, 0, 1, 1);
        float x1 = imageX + b.x * imageW, y1 = imageY + b.y * imageH, x2 = x1 + b.w * imageW, y2 = y1 + b.h * imageH;
        c.fill(imageX, imageY, imageX + imageW, y1, 0xA0000000);
        c.fill(imageX, y2, imageX + imageW, imageY + imageH, 0xA0000000);
        c.fill(imageX, y1, x1, y2, 0xA0000000);
        c.fill(x2, y1, imageX + imageW, y2, 0xA0000000);
        c.fill(x1, y1, x2, y1 + 1, 0xFFFFFFFF);
        c.fill(x1, y2 - 1, x2, y2, 0xFFFFFFFF);
        c.fill(x1, y1, x1 + 1, y2, 0xFFFFFFFF);
        c.fill(x2 - 1, y1, x2, y2, 0xFFFFFFFF);
        c.text("Preview", c.width() - 70, 26, 0xFFFFFFFF);
        c.image(frame, c.width() - 70, 38, 50, 100, b.x, b.y, b.x + b.w, b.y + b.h);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        float y = 26;
        for (String name : files()) {
            if (inside(mx, my, 10, y, 110, 14)) {
                select(name);
                return true;
            }
            y += 16;
        }
        if (mx >= 10 && mx < 120 && my > imageY + imageH - 10) {
            Config.data.banner.file = "";
            Config.data.banner.enabled = false;
            game.reloadBanner();
        }
        return true;
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        Config.Banner b = Config.data.banner;
        if (x < 125 || imageW <= 0) return;
        b.x = (float) Math.clamp(b.x + dx / imageW, 0, 1 - b.w);
        b.y = (float) Math.clamp(b.y + dy / imageH, 0, 1 - b.h);
    }

    @Override
    public void scroll(double x, double y, double amount) {
        Config.Banner b = Config.data.banner;
        float factor = amount > 0 ? 0.92f : 1 / 0.92f;
        factor = Math.min(factor, Math.min(1 / b.w, 1 / b.h));
        if (b.w * factor < 0.05f) return;
        float cx = b.x + b.w / 2, cy = b.y + b.h / 2;
        b.w = Math.min(1, b.w * factor);
        b.h = Math.min(1, b.h * factor);
        b.x = Math.clamp(cx - b.w / 2, 0, 1 - b.w);
        b.y = Math.clamp(cy - b.h / 2, 0, 1 - b.h);
    }

    @Override
    public void dropped(List<Path> paths) {
        for (Path path : paths) {
            String name = path.getFileName().toString();
            if (!name.toLowerCase().matches(".*\\.(png|jpe?g|gif)")) continue;
            try {
                Files.createDirectories(folder());
                Files.copy(path, folder().resolve(name), StandardCopyOption.REPLACE_EXISTING);
                select(name);
            } catch (IOException e) {
                System.err.println("pioneers_utility: cannot import " + path + ": " + e);
            }
        }
    }
}
