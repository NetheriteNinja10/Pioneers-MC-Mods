package org.pioneers.utility.core;

import java.util.List;

/** Binds chat messages and commands to keys. */
public final class MacrosView extends UiView {
    private static final int ROW = 18, TOP = 50, KEY = 90, MOST = 50;

    private final Entry entry = new Entry();
    private final Game game;
    /** the macro whose key is being pressed */
    private Config.Macro binding;
    private int width, height, first;
    private float left, panel, textWidth;

    public MacrosView(Game game) {
        this.game = game;
    }

    private int shown() {
        return Math.max(1, (height - TOP - 46) / ROW);
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = c.width();
        height = c.height();
        panel = Math.min(width - 12, 400);
        left = (width - panel) / 2;
        textWidth = panel - KEY - 60;
        List<Config.Macro> macros = Config.data.macros;
        first = Math.max(0, Math.min(first, macros.size() - shown()));
        int rows = Math.min(macros.size() - first, shown());
        float bottom = TOP + rows * ROW;
        c.fill(left - 6, 6, left + panel + 6, bottom + 36, 0xE0101218);
        c.text("Chat macros", left, 12, 0xFFFFD45A);
        c.text("Start with / for a command. Backspace unbinds a key.", left, 24, 0xFF9A9AA8);
        c.text("Message or command", left, 38, 0xFF9A9AA8);
        c.text("Key", left + textWidth + 4, 38, 0xFF9A9AA8);
        String warning = null;
        for (int i = 0; i < rows; i++) {
            Config.Macro m = macros.get(first + i);
            float y = TOP + i * ROW, keyAt = left + textWidth + 4;
            entry.draw(c, m, m.text.isEmpty() ? "(click to type)" : m.text, left, y, textWidth);
            String use = m.key.isEmpty() || !m.enabled ? null : game.keyUse(m.key);
            String label = m == binding ? "press a key" : m.key.isEmpty() ? "not bound" : game.keyName(m.key);
            button(c, keyAt, y, KEY, 13, "", mx, my);
            c.text(label, keyAt + (KEY - c.textWidth(label)) / 2, y + 3, !m.enabled ? 0xFF6C6C78 : use != null ? 0xFFFFD45A : 0xFFFFFFFF);
            if (use != null && (warning == null || inside(mx, my, keyAt, y, KEY, 13))) {
                warning = game.keyName(m.key) + " is also: " + use;
            }
            float onAt = left + panel - 52;
            String on = m.enabled ? "On" : "Off";
            button(c, onAt, y, 26, 13, "", mx, my);
            c.text(on, onAt + (26 - c.textWidth(on)) / 2, y + 3, m.enabled ? 0xFF7CE07C : 0xFF9A9AA8);
            button(c, left + panel - 22, y, 22, 13, "X", mx, my);
        }
        if (macros.size() < MOST) button(c, left, bottom + 2, 90, 14, "Add a macro", mx, my);
        button(c, left + panel - 60, bottom + 2, 60, 14, "Done", mx, my);
        if (warning != null) c.text(warning, left, bottom + 22, 0xFFFFD45A);
    }

    @Override
    public boolean click(double x, double y, int button) {
        List<Config.Macro> macros = Config.data.macros;
        entry.commit();
        int rows = Math.min(macros.size() - first, shown());
        for (int i = 0; i < rows; i++) {
            Config.Macro m = macros.get(first + i);
            float row = TOP + i * ROW;
            if (inside(x, y, left, row, textWidth, 13)) {
                entry.startText(m, m.text, Macros.LONGEST, t -> m.text = t);
            } else if (inside(x, y, left + textWidth + 4, row, KEY, 13)) {
                binding = m;
            } else if (inside(x, y, left + panel - 52, row, 26, 13)) {
                m.enabled = !m.enabled;
                Config.save();
            } else if (inside(x, y, left + panel - 22, row, 22, 13)) {
                macros.remove(m);
                return true;
            }
        }
        float bottom = TOP + rows * ROW + 2;
        if (macros.size() < MOST && inside(x, y, left, bottom, 90, 14)) {
            macros.add(new Config.Macro());
            first = macros.size();
        } else if (inside(x, y, left + panel - 60, bottom, 60, 14)) {
            game.back();
        }
        return true;
    }

    @Override
    public boolean capturing() {
        return binding != null;
    }

    @Override
    public void captured(String key) {
        if (binding != null && key != null) binding.key = key.equals("key.keyboard.backspace") ? "" : key;
        binding = null;
        Config.save();
    }

    @Override
    public void scroll(double x, double y, double amount) {
        first -= (int) Math.signum(amount);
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

    @Override
    public void closed() {
        entry.commit();
        Config.save();
    }
}
