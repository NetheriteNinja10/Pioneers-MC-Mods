package org.pioneers.utility.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Save the current settings under a name, load a saved or built-in setup, or add one somebody sent you. */
public final class PresetView extends UiView {
    private static final int ROW = 18;
    private final Game game;
    private final Entry entry = new Entry();
    private String name = "My setup";
    private String note = "Drop a preset .zip here to add it.";
    private int scroll;
    private float left, width, height;

    public PresetView(Game game) {
        this.game = game;
    }

    private List<String> all() {
        List<String> names = new ArrayList<>(Presets.BUILT_IN);
        names.addAll(Presets.saved());
        return names;
    }

    private boolean builtIn(int index) {
        return index < Presets.BUILT_IN.size();
    }

    private int rows() {
        return Math.max(1, (int) ((height - 78) / ROW));
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = Math.min(c.width() - 12, 320);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        c.fill(left - 4, 4, left + width + 4, height + 8, 0xD0101218);
        c.text("Presets", left + 2, 11, 0xFFFFD45A);
        entry.draw(c, "name", name, left, 24, width - 96);
        button(c, left + width - 92, 23, 92, 15, "Save current", mx, my);
        c.text(note, left + 2, 43, 0xFF9AA4B8);
        List<String> names = all();
        for (int i = 0; i < rows() && i + scroll < names.size(); i++) {
            int at = i + scroll;
            float y = 56 + i * ROW;
            c.fill(left, y, left + width, y + ROW - 2, 0x18FFFFFF);
            c.text(names.get(at) + (builtIn(at) ? "  (built in)" : ""), left + 4, y + 4, 0xFFFFFFFF);
            button(c, left + width - 100, y + 1, 48, 14, "Load", mx, my);
            if (!builtIn(at)) button(c, left + width - 50, y + 1, 50, 14, "Delete", mx, my);
        }
        button(c, left, height - 12, width, 16, "Open the presets folder (to share one)", mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        entry.commit();
        if (inside(mx, my, left, 24, width - 96, 13)) {
            entry.startText("name", name, typed -> name = typed);
            return true;
        }
        if (inside(mx, my, left + width - 92, 23, 92, 15)) {
            String clean = Presets.clean(name);
            if (clean.isEmpty() || Presets.BUILT_IN.contains(clean)) {
                note = "Choose another name.";
                return true;
            }
            try {
                Presets.save(clean);
                note = "Saved \"" + clean + "\".";
            } catch (IOException e) {
                note = "Could not save: " + e.getMessage();
            }
            return true;
        }
        if (inside(mx, my, left, height - 12, width, 16)) {
            game.openFolder(Config.dir.resolve(Presets.FOLDER));
            return true;
        }
        List<String> names = all();
        for (int i = 0; i < rows() && i + scroll < names.size(); i++) {
            int at = i + scroll;
            float y = 56 + i * ROW;
            try {
                if (inside(mx, my, left + width - 100, y + 1, 48, 14)) {
                    if (builtIn(at)) Presets.builtIn(names.get(at));
                    else Presets.load(names.get(at));
                    game.reloadBanner();
                    game.rebuildReplacements();
                    note = "Loaded \"" + names.get(at) + "\".";
                    return true;
                }
                if (!builtIn(at) && inside(mx, my, left + width - 50, y + 1, 50, 14)) {
                    Presets.delete(names.get(at));
                    note = "Deleted \"" + names.get(at) + "\".";
                    return true;
                }
            } catch (IOException e) {
                note = "Failed: " + e.getMessage();
                return true;
            }
        }
        return false;
    }

    @Override
    public void dropped(List<Path> files) {
        for (Path file : files) {
            if (!file.toString().toLowerCase().endsWith(".zip")) {
                note = "Presets are .zip files.";
                continue;
            }
            try {
                Presets.add(file);
                note = "Added. Press Load to use it.";
            } catch (IOException e) {
                note = "Could not add: " + e.getMessage();
            }
        }
    }

    @Override
    public void scroll(double x, double y, double amount) {
        scroll = Math.max(0, Math.min(Math.max(0, all().size() - rows()), scroll - (int) Math.signum(amount)));
    }

    @Override
    public void typed(char ch) {
        entry.typed(ch);
    }

    @Override
    public void key(int code) {
        entry.key(code);
    }

    @Override
    public boolean typing() {
        return entry.active();
    }
}
