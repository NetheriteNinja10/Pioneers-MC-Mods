package org.pioneers.utility.core;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** The rows for one object's annotated fields, with buttons below, in a scrolling area. */
final class OptionList {
    record Action(String label, Runnable run) {
    }

    private record Row(Object owner, Field field, Opt opt) {
    }

    private static final int ROW = 18;
    private final Entry entry = new Entry();
    private Object owner;
    private Predicate<String> hidden = name -> false;
    private List<Action> actions = List.of();
    private float x, top, width, bottom, scroll;
    private Row dragging;
    private int channel;

    /** Shows another object; the scroll position stays only for the same one. */
    void bind(Object owner, Predicate<String> hidden, List<Action> actions) {
        if (this.owner != owner) {
            entry.commit();
            scroll = 0;
        }
        this.owner = owner;
        this.hidden = hidden;
        this.actions = actions;
    }

    boolean typing() {
        return entry.active();
    }

    void commit() {
        entry.commit();
    }

    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        if (owner == null) return rows;
        for (Field field : owner.getClass().getFields()) {
            Opt opt = field.getAnnotation(Opt.class);
            if (opt != null && !hidden.test(field.getName())) rows.add(new Row(owner, field, opt));
        }
        return rows;
    }

    private static float height(Row row) {
        return ROW + (row.opt.note().isEmpty() ? 0 : 9);
    }

    private boolean visible(float y, float h) {
        return y >= top - 1 && y + h <= bottom;
    }

    private static final int BOX = 38, HEX = 54, SLIDER = 68;

    /** where the controls start; they are 110 wide */
    private float controls() {
        return x + width - 112;
    }

    void render(Canvas c, float x, float top, float width, float bottom, int mx, int my) {
        this.x = x;
        this.top = top;
        this.width = width;
        this.bottom = bottom;
        float y = top - scroll;
        for (Row row : rows()) {
            if (visible(y, height(row))) draw(c, row, y, mx, my);
            y += height(row);
        }
        for (Action action : actions) {
            if (visible(y, ROW)) UiView.button(c, x, y + 1, width, ROW - 2, action.label, mx, my);
            y += ROW;
        }
    }

    private static String shown(Row row, Object value) {
        if (row.opt.colour()) return String.format("%08X", (Integer) value);
        return value instanceof Integer ? value.toString() : String.format("%.2f", ((Number) value).floatValue());
    }

    private void draw(Canvas c, Row row, float y, int mx, int my) {
        float h = height(row);
        c.fill(x, y, x + width, y + h - 1, UiView.inside(mx, my, x, y, width, h) ? 0x30FFFFFF : 0x18FFFFFF);
        c.text(row.opt.value(), x + 4, y + 5, 0xFFFFFFFF);
        String blocked = row.owner instanceof Config.Optimizers && row.field.getName().equals("crystal")
                ? ServerPolicy.crystalReason() : null;
        if (blocked != null) c.text(blocked, x + 4, y + 15, 0xFFFF6060);
        else if (!row.opt.note().isEmpty()) c.text(row.opt.note(), x + 4, y + 15, 0xFF9AA4B8);
        float ctlW = 110, cx = controls();
        Object value = get(row);
        if (value instanceof Boolean on) {
            if (blocked != null) on = false;
            c.fill(cx + 70, y + 2, cx + ctlW, y + 15, on ? 0xFF2E9E55 : 0xFF6A3038);
            c.text(on ? "ON" : "OFF", cx + 90 - c.textWidth(on ? "ON" : "OFF") / 2f, y + 5, 0xFFFFFFFF);
        } else if (value instanceof Enum<?> e) {
            UiView.button(c, cx, y + 2, ctlW, 13, e.name().replace('_', ' '), mx, my);
        } else if (value instanceof String text) {
            entry.draw(c, row.field, text.isEmpty() ? "(click to type)" : text, cx - 40, y + 2, ctlW + 40);
        } else if (value instanceof Number n) {
            if (row.opt.colour()) {
                int argb = (Integer) value;
                int[] parts = {argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24};
                int[] tint = {0xFFD04040, 0xFF40B040, 0xFF4070E0, 0xFFBBBBBB};
                float sw = (ctlW - 16) / 4;
                for (int i = 0; i < 4; i++) {
                    c.fill(cx + i * sw, y + 4, cx + i * sw + sw - 2, y + 13, 0xFF202020);
                    c.fill(cx + i * sw, y + 4, cx + i * sw + (sw - 2) * parts[i] / 255f, y + 13, tint[i]);
                }
                c.fill(cx + ctlW - 13, y + 2, cx + ctlW, y + 15, argb | 0xFF000000);
                entry.draw(c, row.field, shown(row, value), cx - HEX - 3, y + 2, HEX);
            } else {
                float t = (n.floatValue() - row.opt.min()) / (row.opt.max() - row.opt.min());
                float sx = cx + ctlW - SLIDER;
                c.fill(sx, y + 2, cx + ctlW, y + 15, 0xFF202430);
                c.fill(sx, y + 2, sx + SLIDER * Math.max(0, Math.min(1, t)), y + 15, 0xFF4A6FB0);
                entry.draw(c, row.field, shown(row, value), cx, y + 2, BOX);
            }
        }
    }

    private static Object get(Row row) {
        try {
            return row.field.get(row.owner);
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    private static void set(Row row, Object value) {
        try {
            row.field.set(row.owner, value);
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    private static void setNumber(Row row, float v) {
        if (row.field.getType() == int.class) set(row, Math.round(v));
        else set(row, v);
    }

    boolean click(double mx, double my, int button) {
        // a click anywhere else keeps what was typed
        entry.commit();
        float y = top - scroll;
        for (Row row : rows()) {
            float h = height(row);
            if (visible(y, h) && UiView.inside(mx, my, x, y, width, h)) {
                press(row, mx, button);
                return true;
            }
            y += h;
        }
        for (Action action : actions) {
            if (visible(y, ROW) && UiView.inside(mx, my, x, y, width, ROW)) {
                action.run.run();
                return true;
            }
            y += ROW;
        }
        return false;
    }

    private void press(Row row, double mx, int button) {
        Object value = get(row);
        if (value instanceof Boolean on) {
            set(row, !on);
        } else if (value instanceof Enum<?> e) {
            Object[] all = e.getDeclaringClass().getEnumConstants();
            set(row, all[Math.floorMod(e.ordinal() + (button == 1 ? -1 : 1), all.length)]);
        } else if (value instanceof String text) {
            if (mx >= controls() - 40) entry.startText(row.field, text, typed -> set(row, typed.trim()));
        } else if (mx >= controls() + (row.opt.colour() ? 0 : 110 - SLIDER)) {
            dragging = row;
            channel = Math.max(0, Math.min(3, (int) ((mx - controls()) / (94f / 4))));
            drag(mx);
        } else if (mx >= controls() - (row.opt.colour() ? HEX + 3 : 0)) {
            entry.start(row.field, shown(row, value), text -> {
                if (row.opt.colour()) {
                    Integer colour = Entry.colour(text, (Integer) get(row));
                    if (colour != null) set(row, colour);
                } else {
                    // typing may go past the slider; only below a positive minimum is not meaningful
                    float low = row.opt.min() < 0 ? -1_000_000 : row.opt.min();
                    float high = row.opt.hard() > 0 ? row.opt.hard() : 1_000_000;
                    Float v = Entry.number(text, low, high);
                    if (v != null) setNumber(row, v);
                }
            });
        }
    }

    void drag(double mx) {
        if (dragging == null) return;
        float cx = controls();
        if (dragging.opt.colour()) {
            float sw = 94f / 4;
            int v = Math.round(255 * (float) Math.max(0, Math.min(1, (mx - cx - channel * sw) / (sw - 2))));
            int shift = new int[] {16, 8, 0, 24}[channel];
            set(dragging, (Integer) get(dragging) & ~(255 << shift) | v << shift);
            return;
        }
        Opt opt = dragging.opt;
        float t = (float) Math.max(0, Math.min(1, (mx - cx - (110 - SLIDER)) / SLIDER));
        float v = opt.min() + t * (opt.max() - opt.min());
        setNumber(dragging, Math.round(v / opt.step()) * opt.step());
    }

    void release() {
        dragging = null;
    }

    void scroll(double amount) {
        float total = actions.size() * ROW;
        for (Row row : rows()) total += height(row);
        scroll = (float) Math.max(0, Math.min(Math.max(0, total - (bottom - top) + ROW), scroll - amount * ROW));
    }

    void typed(char ch) {
        entry.typed(ch);
    }

    void key(int code) {
        entry.key(code);
    }
}
