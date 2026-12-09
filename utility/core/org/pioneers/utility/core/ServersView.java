package org.pioneers.utility.core;

import java.util.List;

/** The servers that get their own button on the main menu. */
public final class ServersView extends UiView {
    private static final int ROW = 18, MOST = 12;

    private final Entry entry = new Entry();
    private final Game game;
    private int width;
    private float left, nameWidth, addressWidth;

    public ServersView(Game game) {
        this.game = game;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = c.width();
        float panel = Math.min(width - 12, 360);
        left = (width - panel) / 2;
        nameWidth = panel * 0.35f;
        addressWidth = panel - nameWidth - 30;
        List<Config.Server> servers = Config.data.menu.servers;
        float height = 54 + servers.size() * ROW;
        c.fill(left - 6, 6, left + panel + 6, 6 + height, 0xE0101218);
        c.text("Servers on the main menu", left, 12, 0xFFFFD45A);
        c.text("Name", left, 26, 0xFF9A9AA8);
        c.text("Address", left + nameWidth + 4, 26, 0xFF9A9AA8);
        for (int i = 0; i < servers.size(); i++) {
            Config.Server s = servers.get(i);
            float y = 36 + i * ROW;
            entry.draw(c, "name" + i, s.name.isEmpty() ? "(name)" : s.name, left, y, nameWidth);
            entry.draw(c, "address" + i, s.address.isEmpty() ? "(address)" : s.address, left + nameWidth + 4, y, addressWidth);
            button(c, left + panel - 22, y, 22, 13, "X", mx, my);
        }
        float y = 38 + servers.size() * ROW;
        if (servers.size() < MOST) button(c, left, y, 90, 14, "Add a server", mx, my);
        button(c, left + panel - 60, y, 60, 14, "Done", mx, my);
    }

    @Override
    public boolean click(double x, double y, int button) {
        List<Config.Server> servers = Config.data.menu.servers;
        float panel = Math.min(width - 12, 360);
        entry.commit();
        for (int i = 0; i < servers.size(); i++) {
            Config.Server s = servers.get(i);
            float row = 36 + i * ROW;
            if (inside(x, y, left, row, nameWidth, 13)) {
                entry.startText("name" + i, s.name, t -> s.name = t.trim());
            } else if (inside(x, y, left + nameWidth + 4, row, addressWidth, 13)) {
                entry.startText("address" + i, s.address, t -> s.address = t.trim());
            } else if (inside(x, y, left + panel - 22, row, 22, 13)) {
                Config.data.menu.places.remove(MenuLayout.key(s));
                servers.remove(i);
                return true;
            }
        }
        float row = 38 + servers.size() * ROW;
        if (servers.size() < MOST && inside(x, y, left, row, 90, 14)) {
            servers.add(new Config.Server());
            Config.data.menu.enabled = true;
        } else if (inside(x, y, left + panel - 60, row, 60, 14)) {
            game.back();
        }
        return true;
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
