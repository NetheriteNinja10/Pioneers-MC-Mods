package org.pioneers.renderer.far;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldSection;
import me.cortex.voxy.common.world.other.Mapper;
import me.cortex.voxy.commonImpl.WorldIdentifier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.Blocks;

/**
 * Reads the land Voxy remembers, on a thread of its own: heights for the shadow map and crying obsidian for the glow.
 * It uses Voxy's level with voxels 4 blocks wide, which is exactly one cell of the map. Only loaded when Voxy is.
 */
final class VoxySource {
    private static final int LEVEL = 2, VOXELS = 32, WIDE = VOXELS * FarMap.CELL, REACH = 32;

    /** One 128 by 128 block column: a height for each of its 32 by 32 cells, and the crying obsidian in it. */
    record Column(int x, int z, short[] heights, List<FarGlow.Patch> patches) {
    }

    static final ConcurrentLinkedQueue<Column> FOUND = new ConcurrentLinkedQueue<>();
    private static final Object LOCK = new Object();
    private static Thread thread;
    private static volatile boolean running;
    private static volatile int centreX, centreZ;
    /** The lowest column the map covers: columns outside it would be thrown away, so they are left for later. */
    private static volatile long window;
    private static ClientLevel reading;

    private VoxySource() {
    }

    static void frame(ClientLevel level, double x, double z, int originX, int originZ) {
        window = key(Math.floorDiv(originX, VOXELS), Math.floorDiv(originZ, VOXELS));
        centreX = Math.floorDiv((int) Math.floor(x), WIDE);
        centreZ = Math.floorDiv((int) Math.floor(z), WIDE);
        if (level == reading && running) return;
        WorldEngine engine = WorldIdentifier.ofEngineNullable(level);
        if (engine == null) return;
        stop();
        reading = level;
        running = true;
        int bottom = Math.floorDiv(level.getMinY(), WIDE), top = Math.floorDiv(level.getMaxY(), WIDE);
        thread = new Thread(() -> read(engine, bottom, top), "Pioneers far terrain");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    /** Returns only once the thread no longer touches Voxy, so Voxy can safely close. */
    static void stop() {
        running = false;
        synchronized (LOCK) {
            thread = null;
            FOUND.clear();
            reading = null;
        }
    }

    private static void read(WorldEngine engine, int bottom, int top) {
        Set<Long> done = new HashSet<>();
        long[] data = new long[VOXELS * VOXELS * VOXELS];
        Thread self = Thread.currentThread();
        long seen = window;
        try {
            while (running && thread == self) {
                long now = window;
                if (now != seen) {
                    // the map moved and forgot what fell outside it: read that again if it comes back
                    long was = seen;
                    done.removeIf(column -> !inside(was, column) || !inside(now, column));
                    seen = now;
                }
                long next = nearest(done, seen);
                if (next == Long.MIN_VALUE || FOUND.size() > 48) {
                    Thread.sleep(200);
                    continue;
                }
                synchronized (LOCK) {
                    if (!running || thread != self || !engine.isLive()) break;
                    engine.markActive();
                    Column column = column(engine, (int) (next >> 32), (int) next, bottom, top, data);
                    done.add(next);
                    if (column != null) FOUND.add(column);
                }
                Thread.sleep(2);
            }
        } catch (InterruptedException ignored) {
            // the game is closing
        } catch (RuntimeException e) {
            org.pioneers.renderer.PioneersRenderer.LOGGER.warn("Could not read Voxy's terrain; far shadows stay near", e);
        }
    }

    /** The closest column not yet read, searched ring by ring around the player. */
    private static long nearest(Set<Long> done, long within) {
        int cx = centreX, cz = centreZ;
        for (int ring = 0; ring < REACH; ring++) {
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z += Math.abs(x) == ring ? 1 : Math.max(1, 2 * ring)) {
                    long key = key(cx + x, cz + z);
                    if (inside(within, key) && !done.contains(key)) return key;
                }
            }
        }
        return Long.MIN_VALUE;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private static boolean inside(long within, long column) {
        int wide = FarMap.SIZE / VOXELS;
        int x = (int) (column >> 32) - (int) (within >> 32), z = (int) column - (int) within;
        return x >= 0 && x < wide && z >= 0 && z < wide;
    }

    private static Column column(WorldEngine engine, int x, int z, int bottom, int top, long[] data) {
        short[] heights = null;
        List<FarGlow.Patch> patches = null;
        Set<Integer> crying = null;
        for (int y = top; y >= bottom; y--) {
            WorldSection section = engine.acquireIfExists(LEVEL, x, y, z);
            if (section == null) continue;
            try {
                section.copyDataTo(data);
            } finally {
                section.release();
            }
            if (heights == null) {
                heights = new short[VOXELS * VOXELS];
                java.util.Arrays.fill(heights, FarMap.UNKNOWN);
                patches = new ArrayList<>();
                crying = new HashSet<>();
                for (Mapper.StateEntry entry : engine.getMapper().getStateEntries()) {
                    if (entry.state.is(Blocks.CRYING_OBSIDIAN)) crying.add(entry.id);
                }
            }
            int count = 0;
            long sumX = 0, sumY = 0, sumZ = 0;
            for (int vy = VOXELS - 1; vy >= 0; vy--) {
                for (int vz = 0; vz < VOXELS; vz++) {
                    for (int vx = 0; vx < VOXELS; vx++) {
                        long voxel = data[WorldSection.getIndex(vx, vy, vz)];
                        if (Mapper.isAir(voxel)) continue;
                        int cell = vz * VOXELS + vx;
                        if (heights[cell] == FarMap.UNKNOWN) heights[cell] = (short) (y * WIDE + (vy + 1) * FarMap.CELL);
                        if (!crying.isEmpty() && crying.contains(Mapper.getBlockId(voxel)) && exposed(data, vx, vy, vz)) {
                            count++;
                            sumX += vx;
                            sumY += vy;
                            sumZ += vz;
                        }
                    }
                }
            }
            if (count > 0) {
                patches.add(new FarGlow.Patch(x * WIDE + (sumX / (float) count + 0.5f) * FarMap.CELL,
                        y * WIDE + (sumY / (float) count + 0.5f) * FarMap.CELL,
                        z * WIDE + (sumZ / (float) count + 0.5f) * FarMap.CELL, count * 4));
            }
        }
        return heights == null ? null : new Column(x, z, heights, patches);
    }

    private static boolean exposed(long[] data, int x, int y, int z) {
        return x == 0 || y == 0 || z == 0 || x == VOXELS - 1 || y == VOXELS - 1 || z == VOXELS - 1
                || Mapper.isAir(data[WorldSection.getIndex(x - 1, y, z)]) || Mapper.isAir(data[WorldSection.getIndex(x + 1, y, z)])
                || Mapper.isAir(data[WorldSection.getIndex(x, y - 1, z)]) || Mapper.isAir(data[WorldSection.getIndex(x, y + 1, z)])
                || Mapper.isAir(data[WorldSection.getIndex(x, y, z - 1)]) || Mapper.isAir(data[WorldSection.getIndex(x, y, z + 1)]);
    }
}
