package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;

/** Drag the main menu's things about, widen them or hide them. */
public final class MenuLayoutView extends UiView {
    private final Game game;
    private Game.MenuItem held;
    private float grabX, grabY;
    private int width, height;
    private double mouseX, mouseY;

    public MenuLayoutView(Game game) {
        this.game = game;
    }

    @Override
    public boolean transparent() {
        return true;
    }

    private List<Game.MenuItem> items() {
        List<Game.MenuItem> out = new ArrayList<>();
        for (Game.MenuItem i : game.menuItems()) {
            if (!i.key().startsWith(MenuLayout.SERVER)) out.add(i);
        }
        List<Config.Server> servers = MenuLayout.servers();
        for (int n = 0; n < servers.size(); n++) out.add(MenuLayout.serverItem(n, servers.get(n), width, height));
        return out;
    }

    private Game.MenuItem under(double x, double y) {
        List<Game.MenuItem> all = items();
        // the last drawn is on top
        for (int i = all.size() - 1; i >= 0; i--) {
            float[] r = MenuLayout.rect(all.get(i), width, height);
            if (inside(x, y, r[0], r[1], r[2], r[3])) return all.get(i);
        }
        return null;
    }

    private float[] reset() {
        return new float[] {width / 2f - 82, height - 20, 80, 16};
    }

    private float[] done() {
        return new float[] {width / 2f + 2, height - 20, 80, 16};
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = c.width();
        height = c.height();
        mouseX = mx;
        mouseY = my;
        List<Game.MenuItem> all = items();
        if (all.isEmpty()) {
            String none = "Visit the main menu once, then come back here";
            c.text(none, (width - c.textWidth(none)) / 2f, height / 2f, 0xFFFFD45A);
        }
        Game.MenuItem over = held != null ? held : under(mx, my);
        for (Game.MenuItem item : all) {
            float[] r = MenuLayout.rect(item, width, height);
            boolean off = MenuLayout.hidden(item.key()), hover = over != null && over.key().equals(item.key());
            c.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], hover ? 0xC03A6EA8 : off ? 0x50101218 : 0xA0303440);
            String label = off ? item.label() + " (hidden)" : item.label();
            while (label.length() > 1 && c.textWidth(label) > r[2] - 4) label = label.substring(0, label.length() - 1);
            c.text(label, r[0] + (r[2] - c.textWidth(label)) / 2, r[1] + (r[3] - 8) / 2, off ? 0xFF8A8A96 : 0xFFFFFFFF);
        }
        if (held != null && Math.abs(MenuLayout.rect(held, width, height)[0]
                + MenuLayout.rect(held, width, height)[2] / 2 - width / 2f) < 1) {
            c.fill(width / 2f, 0, width / 2f + c.pixel(), height, 0xA0FFD45A);
        }
        String help = "Drag to move, scroll to resize, right click to hide or show";
        c.text(help, (width - c.textWidth(help)) / 2f, height - 32, 0xFFFFD45A);
        float[] a = reset(), b = done();
        button(c, a[0], a[1], a[2], a[3], "Reset all", mx, my);
        button(c, b[0], b[1], b[2], b[3], "Done", mx, my);
    }

    @Override
    public boolean click(double x, double y, int button) {
        float[] a = reset(), b = done();
        if (inside(x, y, a[0], a[1], a[2], a[3])) {
            Config.data.menu.places.clear();
            Config.data.menu.logoSize = 1;
            return true;
        }
        if (inside(x, y, b[0], b[1], b[2], b[3])) {
            game.back();
            return true;
        }
        Game.MenuItem item = under(x, y);
        if (item == null) return true;
        Config.data.menu.enabled = true;
        if (button == 1) {
            if (!item.key().equals(MenuLayout.OURS)) {
                Config.Placement p = MenuLayout.placement(item.key());
                p.hidden = !p.hidden;
            }
            return true;
        }
        float[] r = MenuLayout.rect(item, width, height);
        held = item;
        grabX = (float) x - (r[0] + r[2] / 2);
        grabY = (float) y - (r[1] + r[3] / 2);
        return true;
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        if (held != null) MenuLayout.move(held, (float) x - grabX, (float) y - grabY, width, height);
    }

    @Override
    public void release(double x, double y) {
        held = null;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        Game.MenuItem item = under(x, y);
        if (item == null || amount == 0) return;
        Config.data.menu.enabled = true;
        int step = amount > 0 ? 1 : -1;
        if (item.key().equals(MenuLayout.LOGO)) {
            Config.data.menu.logoSize = Math.max(0.3f, Math.min(3, Config.data.menu.logoSize + step * 0.1f));
        } else {
            Config.Placement p = MenuLayout.placement(item.key());
            float now = MenuLayout.rect(item, width, height)[2];
            p.width = Math.max(20, Math.min(width, now + step * 5));
        }
    }

    @Override
    public void key(int code) {
        // arrows nudge what the mouse is over by one
        Game.MenuItem item = under(mouseX, mouseY);
        if (item == null || code < 262 || code > 265) return;
        float[] r = MenuLayout.rect(item, width, height);
        float dx = code == 262 ? 1 : code == 263 ? -1 : 0, dy = code == 264 ? 1 : code == 265 ? -1 : 0;
        Config.data.menu.enabled = true;
        Config.Placement p = MenuLayout.placement(item.key());
        p.moved = true;
        p.x = (r[0] + r[2] / 2 + dx) / width;
        p.y = (r[1] + r[3] / 2 + dy) / height;
    }
}
