package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;

/** Where the things on the main menu go: the game's own places unless the player has moved them. */
public final class MenuLayout {
    public static final String LOGO = "logo", OURS = "pioneers", SERVER = "server:";
    private static final int WIDEST = 120, TALL = 20;

    private MenuLayout() {
    }

    /** the key of the n-th server button */
    public static String key(Config.Server server) {
        return SERVER + server.address;
    }

    /** Servers start beside the game's own buttons: down the right, then down the left. */
    public static Game.MenuItem serverItem(int n, Config.Server server, int screenWidth, int screenHeight) {
        String label = server.name.isBlank() ? server.address : server.name;
        int wide = Math.max(70, Math.min(WIDEST, screenWidth / 2 - 130));
        int top = screenHeight / 4 + 48, rows = Math.max(1, (screenHeight - top - 24) / (TALL + 4));
        int x = n / rows % 2 == 0 ? screenWidth - wide - 4 : 4;
        return new Game.MenuItem(key(server), label, x, top + n % rows * (TALL + 4), wide, TALL);
    }

    /** servers that can be connected to */
    public static List<Config.Server> servers() {
        List<Config.Server> out = new ArrayList<>();
        for (Config.Server s : Config.data.menu.servers) {
            if (!s.address.isBlank()) out.add(s);
        }
        return out;
    }

    /**
     * The player's own logo in place of the game's, inside rect. False leaves the game's to be drawn (VANILLA, or the
     * picture is missing).
     */
    public static boolean logo(Canvas c, float[] r) {
        Config.MainMenu cfg = Config.data.menu;
        if (cfg.logo == Config.Logo.HIDDEN) return true;
        if (cfg.logo == Config.Logo.TEXT) {
            float scale = Math.max(0.5f, r[3] / 16);
            c.push(r[0] + r[2] / 2 - c.textWidth(cfg.title) * scale / 2, r[1] + r[3] / 2 - 4 * scale, scale);
            c.text(cfg.title, 0, 0, cfg.textColour);
            c.pop();
            return true;
        }
        if (cfg.logo != Config.Logo.PICTURE) return false;
        ImageStore.Loaded picture = ImageStore.get("logos", cfg.logoFile, 1024);
        if (picture == null) return false;
        float fit = Math.min(r[2] / picture.animation().width(), r[3] / picture.animation().height());
        float w = picture.animation().width() * fit, h = picture.animation().height() * fit;
        c.image(picture.frame(true), r[0] + (r[2] - w) / 2, r[1] + (r[3] - h) / 2, w, h, 0, 0, 1, 1);
        return true;
    }

    /** a button in the flat style */
    public static void flat(Canvas c, String label, float x, float y, float w, float h, boolean hover, boolean usable) {
        Config.MainMenu cfg = Config.data.menu;
        c.fill(x, y, x + w, y + h, cfg.colour);
        if (hover && usable) {
            c.fill(x, y, x + w, y + h, 0x28FFFFFF);
            c.fill(x, y + h - 1, x + w, y + h, cfg.textColour);
        }
        while (label.length() > 1 && c.textWidth(label) > w - 4) label = label.substring(0, label.length() - 1);
        c.text(label, x + (w - c.textWidth(label)) / 2, y + (h - 8) / 2, usable ? cfg.textColour : 0xFF8A8A96);
    }

    /** {x, y, width, height} for a thing whose usual place is item */
    public static float[] rect(Game.MenuItem item, int screenWidth, int screenHeight) {
        Config.Placement p = Config.data.menu.places.get(item.key());
        float w = item.w(), h = item.h();
        if (item.key().equals(LOGO)) {
            w *= Config.data.menu.logoSize;
            h *= Config.data.menu.logoSize;
        } else if (p != null && p.width > 0) {
            w = p.width;
        }
        if (p == null || !p.moved) {
            return new float[] {item.x() + (item.w() - w) / 2, item.y(), w, h};
        }
        return new float[] {Math.round(p.x * screenWidth - w / 2), Math.round(p.y * screenHeight - h / 2), w, h};
    }

    public static boolean hidden(String key) {
        Config.Placement p = Config.data.menu.places.get(key);
        return p != null && p.hidden && !key.equals(OURS);
    }

    static Config.Placement placement(String key) {
        return Config.data.menu.places.computeIfAbsent(key, k -> new Config.Placement());
    }

    /** Puts a thing's centre at (cx, cy), snapping to the middle of the screen. */
    static void move(Game.MenuItem item, float cx, float cy, int screenWidth, int screenHeight) {
        float[] r = rect(item, screenWidth, screenHeight);
        cx = Math.max(r[2] / 2, Math.min(screenWidth - r[2] / 2, cx));
        cy = Math.max(r[3] / 2, Math.min(screenHeight - r[3] / 2, cy));
        if (Math.abs(cx - screenWidth / 2f) < 4) cx = screenWidth / 2f;
        Config.Placement p = placement(item.key());
        p.moved = true;
        p.x = cx / screenWidth;
        p.y = cy / screenHeight;
    }
}
