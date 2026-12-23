package org.pioneers.renderer.color;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;

/**
 * Light blocks near each other make each other stronger: each one shines further and brighter the more others stand
 * within a few blocks of it. A lone torch is as in vanilla. Only what is seen changes, not the game's own light.
 */
final class LightStack {
    /** The most levels a block can gain, and the strongest a block can then be. */
    static final int MAX_BONUS = 8, MAX_LEVEL = 15 + MAX_BONUS;
    /** How close, in blocks, another light has to be to count. */
    static final int RADIUS = 6;

    private final Int2ObjectOpenHashMap<IntArrayList> grid = new Int2ObjectOpenHashMap<>();
    private final IntArrayList xs = new IntArrayList(), ys = new IntArrayList(), zs = new IntArrayList();
    private final IntArrayList emissions = new IntArrayList();

    void clear() {
        grid.clear();
        xs.clear();
        ys.clear();
        zs.clear();
        emissions.clear();
    }

    /** Coordinates may be negative, down to -64. */
    void add(int x, int y, int z, int emission) {
        grid.computeIfAbsent(key(bin(x), bin(y), bin(z)), k -> new IntArrayList()).add(xs.size());
        xs.add(x);
        ys.add(y);
        zs.add(z);
        emissions.add(emission);
    }

    int size() {
        return xs.size();
    }

    int x(int i) {
        return xs.getInt(i);
    }

    int y(int i) {
        return ys.getInt(i);
    }

    int z(int i) {
        return zs.getInt(i);
    }

    int emission(int i) {
        return emissions.getInt(i);
    }

    /** The level of light {@code i} with its neighbours' help. strength 0 leaves it as it is, 1 is the full effect. */
    int level(int i, float strength) {
        int emission = emissions.getInt(i);
        if (strength <= 0) return emission;
        double perDoubling = 3.5 * strength;
        // past this sum the bonus is at its most, so stop counting: a lava lake costs no more than a few torches
        double enough = Math.pow(2, MAX_BONUS / perDoubling) - 1;
        double sum = 0;
        int x = xs.getInt(i), y = ys.getInt(i), z = zs.getInt(i);
        search:
        for (int bx = bin(x) - 1; bx <= bin(x) + 1; bx++) {
            for (int by = bin(y) - 1; by <= bin(y) + 1; by++) {
                for (int bz = bin(z) - 1; bz <= bin(z) + 1; bz++) {
                    IntArrayList near = grid.get(key(bx, by, bz));
                    if (near == null) continue;
                    for (int n = 0; n < near.size(); n++) {
                        int j = near.getInt(n);
                        if (j == i) continue;
                        int dx = xs.getInt(j) - x, dy = ys.getInt(j) - y, dz = zs.getInt(j) - z;
                        int squared = dx * dx + dy * dy + dz * dz;
                        if (squared >= RADIUS * RADIUS) continue;
                        sum += emissions.getInt(j) / 15.0 * (1 - Math.sqrt(squared) / RADIUS);
                        if (sum >= enough) break search;
                    }
                }
            }
        }
        int bonus = (int) Math.round(perDoubling * Math.log(1 + sum) / Math.log(2));
        return Math.min(MAX_LEVEL, emission + Math.min(MAX_BONUS, bonus));
    }

    private static int bin(int v) {
        return Math.floorDiv(v + 64, RADIUS);
    }

    private static int key(int x, int y, int z) {
        return (x << 16) ^ (y << 8) ^ z;
    }
}
