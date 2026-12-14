package org.pioneers.utility.core;

import java.util.function.Consumer;

/** A number or hex colour being typed into the box beside a slider. */
final class Entry {
    private Object key;
    private String text = "";
    private boolean fresh, free;
    private int longest;
    private Consumer<String> done;

    boolean active() {
        return key != null;
    }

    /** Opens the box for words, such as a name or an address; typing adds to what is there. */
    void startText(Object key, String value, Consumer<String> done) {
        startText(key, value, 200, done);
    }

    void startText(Object key, String value, int most, Consumer<String> done) {
        start(key, value, done);
        longest = most;
        free = true;
        fresh = false;
    }

    /** Opens the box; the first character typed replaces the value. */
    void start(Object key, String value, Consumer<String> done) {
        commit();
        free = false;
        this.key = key;
        this.text = value;
        this.done = done;
        fresh = true;
    }

    void draw(Canvas c, Object box, String value, float x, float y, float w) {
        boolean editing = box.equals(key);
        c.fill(x, y, x + w, y + 13, editing ? 0xFF46506A : 0xFF202430);
        String shown = editing ? text + (System.currentTimeMillis() % 1000 < 500 ? "_" : "") : value;
        // long text shows its end, where the typing happens
        while (shown.length() > 1 && c.textWidth(shown) > w - 5) shown = shown.substring(1);
        c.text(shown, x + 3, y + 3, 0xFFFFFFFF);
    }

    void typed(char ch) {
        if (key == null || (free ? ch < 32 || ch == 127 : "0123456789abcdefABCDEF.,-#".indexOf(ch) < 0)) return;
        if (fresh) text = "";
        fresh = false;
        if (text.length() < (free ? longest : 9)) text += ch;
    }

    /** GLFW key codes: Enter keeps the value, Escape drops it. */
    void key(int code) {
        if (key == null) return;
        if (code == 257 || code == 335) {
            commit();
        } else if (code == 256) {
            key = null;
        } else if (code == 259 && !text.isEmpty()) {
            text = text.substring(0, text.length() - 1);
            fresh = false;
        }
    }

    void commit() {
        if (key == null) return;
        key = null;
        done.accept(text);
    }

    /** The typed number within [min, max], or null if it is not one. */
    static Float number(String text, float min, float max) {
        try {
            float v = Float.parseFloat(text.replace(',', '.'));
            return Float.isFinite(v) ? Math.max(min, Math.min(max, v)) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** RRGGBB (keeping the old alpha) or AARRGGBB, or null. */
    static Integer colour(String text, int old) {
        String hex = text.startsWith("#") ? text.substring(1) : text;
        if (!hex.matches("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) return null;
        int v = (int) Long.parseLong(hex, 16);
        return hex.length() == 6 ? old & 0xFF000000 | v : v;
    }
}
