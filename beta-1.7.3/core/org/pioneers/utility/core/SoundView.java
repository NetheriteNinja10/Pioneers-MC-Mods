package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Choose sounds and how loud each may be, everywhere or only around a point. */
public final class SoundView extends UiView {
    private static final int ROW = 15, LIST = 76;
    private static final String[] MODES = {"Recent", "All", "Muffled"};
    private final Game game;
    private final Entry entry = new Entry();
    private int mode, scroll;
    /** -1 for everywhere, else the index of an area */
    private int area = -1;
    private String query = "", dragging;
    private float left, width, height;

    public SoundView(Game game) {
        this.game = game;
        if (Muffler.recent().isEmpty()) mode = 1;
    }

    private Map<String, Float> volumes() {
        return area < 0 ? Config.data.sounds.volumes : Config.data.sounds.areas.get(area).volumes;
    }

    private List<String> matches() {
        List<String> from = mode == 0 ? Muffler.recent()
                : new ArrayList<>(mode == 1 ? game.soundIds() : volumes().keySet());
        if (mode != 0) from.sort(null);
        if (!query.isEmpty()) from.removeIf(id -> !id.contains(query));
        return from;
    }

    private int rows() {
        return Math.max(1, (int) ((height + 4 - LIST) / ROW));
    }

    private float tabWidth() {
        return (width - 74) / (Config.data.sounds.areas.size() + 1);
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = Math.min(c.width() - 12, 420);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        List<Config.Area> areas = Config.data.sounds.areas;
        if (area >= areas.size()) area = -1;
        c.fill(left - 4, 4, left + width + 4, height + 8, 0xD0101218);
        c.text("Sound muffler" + (Config.data.sounds.enabled ? "" : " (off)"), left + 2, 10, 0xFFFFD45A);

        // where the list below applies
        float tab = Math.min(tabWidth(), 70);
        for (int i = -1; i < areas.size(); i++) {
            float x = left + (i + 1) * tab;
            button(c, x, 21, tab - 2, 14, i < 0 ? "Everywhere" : "Area " + (i + 1), mx, my);
            if (i == area) c.fill(x, 35, x + tab - 2, 36, 0xFFFFD45A);
        }
        button(c, left + width - 72, 21, 72, 14, "+ Area here", mx, my);
        if (area >= 0) {
            Config.Area a = areas.get(area);
            c.text(String.format("around %.0f %.0f %.0f, radius", a.x, a.y, a.z), left + 2, 43, 0xFF9AA4B8);
            entry.draw(c, "radius", String.format("%.0f", a.radius), left + width - 112, 40, 36);
            button(c, left + width - 72, 40, 72, 13, "Delete area", mx, my);
        } else {
            c.text("Click a bar to set how loud a sound may be.", left + 2, 43, 0xFF9AA4B8);
        }
        for (int i = 0; i < MODES.length; i++) {
            button(c, left + i * 54, 57, 52, 14, MODES[i], mx, my);
            if (i == mode) c.fill(left + i * 54, 71, left + i * 54 + 52, 72, 0xFFFFD45A);
        }
        c.fill(left + 164, 57, left + width, 71, 0xFF202430);
        c.text(query.isEmpty() ? "type to search" : query + "_", left + 168, 60, query.isEmpty() ? 0xFF808080 : 0xFFFFFFFF);

        List<String> ids = matches();
        float bar = left + width - 132;
        for (int i = 0; i < rows() && i + scroll < ids.size(); i++) {
            String id = ids.get(i + scroll);
            float y = LIST + i * ROW;
            float volume = volumes().getOrDefault(id, 1f);
            c.fill(left, y, left + width, y + ROW - 1, 0x18FFFFFF);
            String name = id.replace("minecraft:", "");
            while (name.length() > 4 && c.textWidth(name) > width - 140) name = name.substring(1);
            c.text(name, left + 3, y + 3, volume < 1 ? 0xFFFFD45A : 0xFFFFFFFF);
            c.fill(bar, y + 2, bar + 80, y + 12, 0xFF202430);
            c.fill(bar, y + 2, bar + 80 * volume, y + 12, volume < 1 ? 0xFFB0803A : 0xFF4A6FB0);
            c.text(Math.round(volume * 100) + "%", bar + 84, y + 3, 0xFFFFFFFF);
            button(c, left + width - 22, y + 1, 22, 12, ">", mx, my);
        }
        if (ids.isEmpty()) c.text("Nothing to show.", left + 3, LIST + 3, 0xFF9AA4B8);
    }

    private void set(String id, double mx) {
        float v = Math.round(20 * (float) Math.max(0, Math.min(1, (mx - (left + width - 132)) / 80))) / 20f;
        if (v >= 1) volumes().remove(id);
        else volumes().put(id, v);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        entry.commit();
        List<Config.Area> areas = Config.data.sounds.areas;
        float tab = Math.min(tabWidth(), 70);
        for (int i = -1; i < areas.size(); i++) {
            if (inside(mx, my, left + (i + 1) * tab, 21, tab - 2, 14)) {
                area = i;
                scroll = 0;
                return true;
            }
        }
        if (inside(mx, my, left + width - 72, 21, 72, 14)) {
            Game.Where where = game.where();
            if (where != null && areas.size() < 8) {
                Config.Area a = new Config.Area();
                a.x = where.x();
                a.y = where.y();
                a.z = where.z();
                a.dimension = where.dimension();
                areas.add(a);
                area = areas.size() - 1;
            }
            return true;
        }
        if (area >= 0) {
            Config.Area a = areas.get(area);
            if (inside(mx, my, left + width - 112, 40, 36, 13)) {
                entry.start("radius", String.format("%.0f", a.radius), text -> {
                    Float v = Entry.number(text, 1, 512);
                    if (v != null) a.radius = v;
                });
                return true;
            }
            if (inside(mx, my, left + width - 72, 40, 72, 13)) {
                areas.remove(area);
                area = -1;
                return true;
            }
        }
        for (int i = 0; i < MODES.length; i++) {
            if (inside(mx, my, left + i * 54, 57, 52, 14)) {
                mode = i;
                scroll = 0;
                return true;
            }
        }
        List<String> ids = matches();
        for (int i = 0; i < rows() && i + scroll < ids.size(); i++) {
            float y = LIST + i * ROW;
            if (!inside(mx, my, left, y, width, ROW)) continue;
            String id = ids.get(i + scroll);
            if (mx >= left + width - 22) {
                game.playSound(id);
            } else if (mx >= left + width - 136 && mx < left + width - 50) {
                dragging = id;
                set(id, mx);
            } else if (mx >= left + width - 50) {
                // the percentage: mute, or back to full
                if (volumes().remove(id) == null) volumes().put(id, 0f);
            }
            return true;
        }
        return false;
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        if (dragging != null) set(dragging, x);
    }

    @Override
    public void release(double x, double y) {
        dragging = null;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        scroll = Math.max(0, Math.min(Math.max(0, matches().size() - rows()), scroll - (int) Math.signum(amount) * 3));
    }

    @Override
    public void typed(char ch) {
        if (entry.active()) {
            entry.typed(ch);
            return;
        }
        if (Character.isLetterOrDigit(ch) || ch == '_' || ch == '.' || ch == ' ') {
            query += ch == ' ' ? '.' : Character.toLowerCase(ch);
            scroll = 0;
        }
    }

    @Override
    public void key(int code) {
        if (entry.active()) entry.key(code);
        else if (code == 259 && !query.isEmpty()) query = query.substring(0, query.length() - 1);
    }

    @Override
    public boolean typing() {
        return entry.active();
    }

    @Override
    public void closed() {
        entry.commit();
        super.closed();
    }
}
