package org.pioneers.beta.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Light blocks near each other make each other stronger: each one shines further and brighter the more others stand
 * within a few blocks of it. A lone torch is as in vanilla. Only what is seen changes, not the game's own light.
 */
final class LightStack {
    /** The most levels a block can gain, and the strongest a block can then be. */
    static final int MAX_BONUS = 8, MAX_LEVEL = 15 + MAX_BONUS;
    private static final int RADIUS = 6;

    record Light(int x, int y, int z, int level, int colour) {
    }

    private final Map<Long, List<Light>> grid = new HashMap<>();

    LightStack(List<Light> lights) {
        for (Light l : lights) grid.computeIfAbsent(key(bin(l.x), bin(l.y), bin(l.z)), k -> new ArrayList<>()).add(l);
    }

    /** The level of a light with its neighbours' help. strength 0 leaves it as it is, 1 is the full effect. */
    int level(Light light, float strength) {
        if (strength <= 0) return light.level;
        double perDoubling = 3.5 * strength;
        // past this sum the bonus is at its most, so stop counting: a lava lake costs no more than a few torches
        double enough = Math.pow(2, MAX_BONUS / perDoubling) - 1;
        double sum = 0;
        search:
        for (int bx = bin(light.x) - 1; bx <= bin(light.x) + 1; bx++) {
            for (int by = bin(light.y) - 1; by <= bin(light.y) + 1; by++) {
                for (int bz = bin(light.z) - 1; bz <= bin(light.z) + 1; bz++) {
                    List<Light> near = grid.get(key(bx, by, bz));
                    if (near == null) continue;
                    for (Light other : near) {
                        if (other == light) continue;
                        int dx = other.x - light.x, dy = other.y - light.y, dz = other.z - light.z;
                        int squared = dx * dx + dy * dy + dz * dz;
                        if (squared >= RADIUS * RADIUS) continue;
                        sum += other.level / 15.0 * (1 - Math.sqrt(squared) / RADIUS);
                        if (sum >= enough) break search;
                    }
                }
            }
        }
        int bonus = (int) Math.round(perDoubling * Math.log(1 + sum) / Math.log(2));
        return Math.min(MAX_LEVEL, light.level + Math.min(MAX_BONUS, bonus));
    }

    private static int bin(int v) {
        return Math.floorDiv(v, RADIUS);
    }

    private static long key(int x, int y, int z) {
        return ((long) x << 40) ^ ((long) (y & 0xFFFFF) << 20) ^ (z & 0xFFFFF);
    }
}
