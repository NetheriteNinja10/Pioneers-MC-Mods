package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Turns chosen sounds down, everywhere or near a saved point. */
public final class Muffler {
    private static final LinkedHashSet<String> RECENT = new LinkedHashSet<>();
    private static Game game;

    private Muffler() {
    }

    public static void init(Game host) {
        game = host;
    }

    /** every sound the game starts, so the list can offer what was just heard */
    public static void heard(String id) {
        RECENT.remove(id);
        RECENT.add(id);
        if (RECENT.size() > 80) RECENT.remove(RECENT.iterator().next());
    }

    /** newest first */
    static List<String> recent() {
        List<String> out = new ArrayList<>(RECENT);
        java.util.Collections.reverse(out);
        return out;
    }

    /** What to multiply the volume of a sound by; relative sounds (interface, music) have no place in the world. */
    public static float factor(String id, double x, double y, double z, boolean relative) {
        Config.Muffler cfg = Config.data.sounds;
        if (!cfg.enabled) return 1;
        float volume = cfg.volumes.getOrDefault(id, 1f);
        if (!relative && !cfg.areas.isEmpty() && game != null) {
            Game.Where where = game.where();
            for (Config.Area area : cfg.areas) {
                if (where == null || !area.dimension.equals(where.dimension())) continue;
                double dx = x - area.x, dy = y - area.y, dz = z - area.z;
                if (dx * dx + dy * dy + dz * dz <= area.radius * area.radius) volume *= area.volumes.getOrDefault(id, 1f);
            }
        }
        return Math.max(0, Math.min(1, volume));
    }
}
