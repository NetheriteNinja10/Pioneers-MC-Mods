package org.pioneers.renderer.color;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.PriorityBlockingQueue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.pioneers.renderer.PioneersRenderer;

/**
 * The colour of block light around the camera, one 16 block section at a time. The textures wrap, so moving
 * only replaces the sections that came into range. A worker floods each section from its 3x3x3 neighbourhood,
 * which holds every light that can reach it.
 */
final class StaticVolume {
    private static final int HEIGHT_SECTIONS = 8;
    private static final long NONE = Long.MIN_VALUE;
    private static final int UPLOADS_PER_FRAME = 96;

    private record Task(long section, double priority) implements Comparable<Task> {
        @Override
        public int compareTo(Task other) {
            return Double.compare(priority, other.priority);
        }
    }

    private record Result(long section, int epoch, byte[] light, byte[] filter, byte[] shade, byte[] dist) {
    }

    private final Cells cells;
    final int sectionsWide;
    final Texture3d light;
    final Texture3d filter;
    /** How much sunlight each block stops: what the shadow rays step through. */
    final Texture3d shade;
    /** One texel per section: 255 where there is anything in {@link #filter} worth stepping through. */
    final Texture3d coarse;
    /** Distance to the nearest block that casts shade, for soft shadow edges and for stepping through air in strides. */
    final Texture3d dist;
    /** One texel per section: 255 where the shade volume holds anything, so rays can cross empty sections. */
    final Texture3d slab;
    /** How far, in blocks, the distance field reaches; past it everything reads as far. */
    static final int DIST_REACH = 6;

    private final long[] owner;
    private final boolean[] hasLight;
    private final boolean[] hasFilter;
    private final boolean[] hasShade;
    private final boolean[] hasDist;

    private final ConcurrentHashMap<Long, Cells.Snapshot> snapshots = new ConcurrentHashMap<>();
    private final LongLinkedOpenHashSet needSnapshot = new LongLinkedOpenHashSet();
    private final ConcurrentHashMap<Long, Boolean> queued = new ConcurrentHashMap<>();
    private final PriorityBlockingQueue<Task> tasks = new PriorityBlockingQueue<>();
    private final ConcurrentLinkedQueue<Result> results = new ConcurrentLinkedQueue<>();
    private final Thread worker;
    private volatile boolean closed;
    private volatile int epoch;
    /** Counts changes to the block data taken off the world. */
    private int changes;
    private volatile int cameraX, cameraY, cameraZ;
    /** How much light blocks strengthen their neighbours, 0 to 1. */
    private volatile float stacking;
    private boolean placed;

    // worker scratch
    /** The light flood's box: a section and as far round it as the strongest light reaches, plain or stacked. */
    private static final int HALO_PLAIN = 16, HALO_LIGHT = LightStack.MAX_LEVEL + 1, BOX = 16 + 2 * HALO_LIGHT;
    private final LightStack stack = new LightStack();
    private final Flood plain = new Flood(16 + 2 * HALO_PLAIN, 16 + 2 * HALO_PLAIN, 16 + 2 * HALO_PLAIN);
    private final Flood stacked = new Flood(BOX, BOX, BOX);
    private final short[] region = new short[BOX * BOX * BOX];

    StaticVolume(Cells cells, int rangeChunks) {
        this.cells = cells;
        sectionsWide = rangeChunks * 2;
        int blocks = sectionsWide * 16;
        light = Texture3d.rgba(blocks, HEIGHT_SECTIONS * 16, blocks, true, true);
        filter = Texture3d.rgba(blocks, HEIGHT_SECTIONS * 16, blocks, false, true);
        shade = Texture3d.red(blocks, HEIGHT_SECTIONS * 16, blocks);
        coarse = Texture3d.red(sectionsWide, HEIGHT_SECTIONS, sectionsWide);
        dist = Texture3d.redSmooth(blocks, HEIGHT_SECTIONS * 16, blocks);
        slab = Texture3d.red(sectionsWide, HEIGHT_SECTIONS, sectionsWide);
        owner = new long[sectionsWide * HEIGHT_SECTIONS * sectionsWide];
        hasLight = new boolean[owner.length];
        hasFilter = new boolean[owner.length];
        hasShade = new boolean[owner.length];
        hasDist = new boolean[owner.length];
        Arrays.fill(owner, NONE);
        worker = new Thread(this::work, "pioneers-light");
        worker.setDaemon(true);
        worker.setPriority(Thread.NORM_PRIORITY - 1);
        worker.start();
    }

    /** Horizontal and vertical reach from the camera that is always inside the window, in blocks. */
    int reachXz() {
        return (sectionsWide / 2 - 1) * 16;
    }

    int reachY() {
        return (HEIGHT_SECTIONS / 2 - 1) * 16;
    }

    private int slot(int x, int y, int z) {
        return (Math.floorMod(y, HEIGHT_SECTIONS) * sectionsWide + Math.floorMod(z, sectionsWide)) * sectionsWide
                + Math.floorMod(x, sectionsWide);
    }

    private boolean inWindow(int x, int y, int z, int margin) {
        int half = sectionsWide / 2, halfY = HEIGHT_SECTIONS / 2;
        return x >= cameraX - half - margin && x < cameraX + half + margin
                && z >= cameraZ - half - margin && z < cameraZ + half + margin
                && y >= cameraY - halfY - margin && y < cameraY + halfY + margin;
    }

    /** Re-centres on the camera's section. */
    void follow(int x, int y, int z) {
        if (placed && x == cameraX && y == cameraY && z == cameraZ) return;
        placed = true;
        cameraX = x;
        cameraY = y;
        cameraZ = z;
        int half = sectionsWide / 2, halfY = HEIGHT_SECTIONS / 2;
        LongArrayList entered = new LongArrayList();
        for (int sy = y - halfY; sy < y + halfY; sy++) {
            for (int sz = z - half; sz < z + half; sz++) {
                for (int sx = x - half; sx < x + half; sx++) {
                    int slot = slot(sx, sy, sz);
                    long section = SectionPos.asLong(sx, sy, sz);
                    if (owner[slot] == section) continue;
                    owner[slot] = section;
                    write(slot, sx, sy, sz, null, null, null, null);
                    entered.add(section);
                }
            }
        }
        int reach = reach();
        snapshots.keySet().removeIf(section ->
                !inWindow(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section), reach));
        // nearest first; neighbours one past the window still feed lights into it
        entered.sort((a, b) -> Double.compare(distance(a), distance(b)));
        for (long section : entered) {
            for (int dy = -reach; dy <= reach; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    for (int dx = -reach; dx <= reach; dx++) {
                        long near = SectionPos.offset(section, dx, dy, dz);
                        if (!snapshots.containsKey(near)) needSnapshot.add(near);
                    }
                }
            }
            if (snapshots.containsKey(section)) enqueue(section);
        }
    }

    private double distance(long section) {
        double dx = SectionPos.x(section) - cameraX;
        double dy = SectionPos.y(section) - cameraY;
        double dz = SectionPos.z(section) - cameraZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Takes block data off the level, within a time budget. */
    void takeSnapshots(ClientLevel level, long budgetNanos) {
        long start = System.nanoTime();
        while (!needSnapshot.isEmpty() && System.nanoTime() - start < budgetNanos) {
            long section = needSnapshot.removeFirstLong();
            int x = SectionPos.x(section), y = SectionPos.y(section), z = SectionPos.z(section);
            int reach = reach();
            if (!inWindow(x, y, z, reach)) continue;
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk == null) continue;
            int index = y - level.getMinSectionY();
            Cells.Snapshot next = index < 0 || index >= chunk.getSectionsCount()
                    ? Cells.Snapshot.EMPTY : cells.snapshot(chunk.getSection(index));
            Cells.Snapshot previous = snapshots.put(section, next);
            if (previous != null && previous.sameAs(next)) continue;
            changes++;
            // a boosted light reaches two sections away: look that far only where there is one to be affected
            int spread = reach == 2 && (next.emits() || previous != null && previous.emits() || lightsAround(section)) ? 2 : 1;
            for (int dy = -spread; dy <= spread; dy++) {
                for (int dz = -spread; dz <= spread; dz++) {
                    for (int dx = -spread; dx <= spread; dx++) {
                        long near = SectionPos.offset(section, dx, dy, dz);
                        if (inWindow(x + dx, y + dy, z + dz, 0)) enqueue(near);
                    }
                }
            }
        }
    }

    /** How many sections away a light can still matter. */
    private int reach() {
        return stacking > 0 ? 2 : 1;
    }

    private boolean lightsAround(long section) {
        for (int i = 0; i < 125; i++) {
            Cells.Snapshot near = snapshots.get(SectionPos.offset(section, i % 5 - 2, i / 25 - 2, i / 5 % 5 - 2));
            if (near != null && near.emits()) return true;
        }
        return false;
    }

    /** Takes effect by reading the world again, as after a colour change. */
    void stacking(float strength) {
        if (strength == stacking) return;
        stacking = strength;
        refresh();
    }

    /** A block changed in this section; it is looked at again on the next pass. */
    void changed(long section) {
        if (snapshots.containsKey(section)) needSnapshot.addAndMoveToFirst(section);
    }

    void chunkLoaded(ClientLevel level, int x, int z) {
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
            if (inWindow(x, y, z, reach())) needSnapshot.add(SectionPos.asLong(x, y, z));
        }
    }

    /** Works until the light around the camera is all there, or the time is up: for frames that are exported. */
    void settle(ClientLevel level, long limitNanos) {
        long end = System.nanoTime() + limitNanos;
        while (pending() > 0 && System.nanoTime() < end) {
            takeSnapshots(level, 5_000_000L);
            upload();
            Thread.onSpinWait();
        }
    }

    /** The colours changed: read every section again. The old light shows until the new one arrives. */
    void refresh() {
        epoch++;
        snapshots.clear();
        changes++;
        tasks.clear();
        queued.clear();
        needSnapshot.clear();
        Arrays.fill(owner, NONE);
        placed = false;
    }

    int changes() {
        return changes;
    }

    Cells.Snapshot snapshot(long section) {
        return snapshots.get(section);
    }

    int pending() {
        return needSnapshot.size() + queued.size() + results.size();
    }

    private void enqueue(long section) {
        if (queued.putIfAbsent(section, Boolean.TRUE) == null) tasks.add(new Task(section, distance(section)));
    }

    void upload() {
        for (int i = 0; i < UPLOADS_PER_FRAME; i++) {
            Result result = results.poll();
            if (result == null) return;
            int x = SectionPos.x(result.section), y = SectionPos.y(result.section), z = SectionPos.z(result.section);
            int slot = slot(x, y, z);
            if (result.epoch != epoch || owner[slot] != result.section) continue;
            write(slot, x, y, z, result.light, result.filter, result.shade, result.dist);
        }
    }

    private void write(int slot, int x, int y, int z, byte[] lightPixels, byte[] filterPixels, byte[] shadePixels,
            byte[] distPixels) {
        int tx = Math.floorMod(x, sectionsWide), ty = Math.floorMod(y, HEIGHT_SECTIONS), tz = Math.floorMod(z, sectionsWide);
        if (lightPixels != null || hasLight[slot]) {
            light.upload(tx * 16, ty * 16, tz * 16, 16, 16, 16, lightPixels);
            hasLight[slot] = lightPixels != null;
        }
        if (shadePixels != null || hasShade[slot]) {
            shade.upload(tx * 16, ty * 16, tz * 16, 16, 16, 16, shadePixels);
            slab.upload(tx, ty, tz, 1, 1, 1, shadePixels == null ? null : new byte[] {(byte) 255});
            hasShade[slot] = shadePixels != null;
        }
        if (distPixels != null || hasDist[slot]) {
            dist.upload(tx * 16, ty * 16, tz * 16, 16, 16, 16, distPixels);
            hasDist[slot] = distPixels != null;
        }
        if (filterPixels != null || hasFilter[slot]) {
            filter.upload(tx * 16, ty * 16, tz * 16, 16, 16, 16, filterPixels);
            coarse.upload(tx, ty, tz, 1, 1, 1, filterPixels != null ? new byte[] {(byte) 255} : null);
            hasFilter[slot] = filterPixels != null;
        }
    }

    private static final int HALO = DIST_REACH;
    private static final int SPAN = 16 + 2 * HALO;
    private final byte[] field = new byte[SPAN * SPAN * SPAN];

    /**
     * Distance, in blocks (chessboard metric, between block centres), from each block of the section to the nearest
     * block that casts shade, looking into the neighbouring sections too. Stored as (reach - distance) * 42 so that
     * zero, what an empty texture holds, means "far". Null when nothing is within reach.
     */
    private byte[] distancePixels(Cells.Snapshot[] near) {
        java.util.Arrays.fill(field, (byte) DIST_REACH);
        boolean any = false;
        for (int i = 0; i < 27; i++) {
            Cells.Snapshot snapshot = near[i];
            if (snapshot == null || snapshot.cells() == null) continue;
            int ox = (i % 3 - 1) * 16 + HALO, oy = (i / 9 - 1) * 16 + HALO, oz = (i / 3 % 3 - 1) * 16 + HALO;
            short[] ids = snapshot.cells();
            for (int y = 0; y < 16; y++) {
                int ry = oy + y;
                if (ry < 0 || ry >= SPAN) continue;
                for (int z = 0; z < 16; z++) {
                    int rz = oz + z;
                    if (rz < 0 || rz >= SPAN) continue;
                    for (int x = 0; x < 16; x++) {
                        int rx = ox + x;
                        if (rx < 0 || rx >= SPAN) continue;
                        int shade = cells.get(ids[y << 8 | z << 4 | x]).shade();
                        if (shade >= 100) {
                            field[(rz * SPAN + ry) * SPAN + rx] = 0;
                            any = true;
                        } else if (shade >= 60) {
                            // a plant counts as one block further off: rays walk past it cell by cell without a soft edge
                            int at = (rz * SPAN + ry) * SPAN + rx;
                            field[at] = (byte) Math.min(field[at], 1);
                            any = true;
                        }
                    }
                }
            }
        }
        if (!any) return null;
        // two sweeps of a 3x3x3 chamfer mask give the exact chessboard distance
        sweep(1);
        sweep(-1);
        byte[] pixels = new byte[4096];
        boolean near0 = false;
        for (int z = 0; z < 16; z++) {
            for (int y = 0; y < 16; y++) {
                int row = ((z + HALO) * SPAN + y + HALO) * SPAN + HALO;
                for (int x = 0; x < 16; x++) {
                    int value = (DIST_REACH - field[row + x]) * 42;
                    if (value != 0) near0 = true;
                    pixels[(z * 16 + y) * 16 + x] = (byte) value;
                }
            }
        }
        return near0 ? pixels : null;
    }

    private void sweep(int direction) {
        int from = direction > 0 ? 0 : SPAN - 1;
        for (int zi = 0; zi < SPAN; zi++) {
            int z = from + direction * zi;
            for (int yi = 0; yi < SPAN; yi++) {
                int y = from + direction * yi;
                for (int xi = 0; xi < SPAN; xi++) {
                    int x = from + direction * xi;
                    int best = field[(z * SPAN + y) * SPAN + x];
                    if (best == 0) continue;
                    for (int dz = -1; dz <= 1; dz++) {
                        int nz = z + dz;
                        if (nz < 0 || nz >= SPAN) continue;
                        for (int dy = -1; dy <= 1; dy++) {
                            int ny = y + dy;
                            if (ny < 0 || ny >= SPAN) continue;
                            for (int dx = -1; dx <= 1; dx++) {
                                // only neighbours this sweep has already finished
                                int order = dz * 9 + dy * 3 + dx;
                                if (direction > 0 ? order >= 0 : order <= 0) continue;
                                int nx = x + dx;
                                if (nx < 0 || nx >= SPAN) continue;
                                int candidate = field[(nz * SPAN + ny) * SPAN + nx] + 1;
                                if (candidate < best) best = candidate;
                            }
                        }
                    }
                    field[(z * SPAN + y) * SPAN + x] = (byte) best;
                }
            }
        }
    }

    private void work() {
        while (!closed) {
            try {
                Task task = tasks.take();
                // removed first: a change during the computation queues it again
                queued.remove(task.section);
                int started = epoch;
                Result result = compute(task.section, started);
                if (result != null) results.add(result);
            } catch (InterruptedException e) {
                return;
            } catch (RuntimeException e) {
                PioneersRenderer.LOGGER.error("Colour light worker failed on a section", e);
            }
        }
    }

    private Result compute(long section, int started) {
        Cells.Snapshot centre = snapshots.get(section);
        if (centre == null) return null;
        Cells.Snapshot[] near = new Cells.Snapshot[27];
        for (int i = 0; i < 27; i++) {
            near[i] = snapshots.get(SectionPos.offset(section, i % 3 - 1, i / 9 - 1, i / 3 % 3 - 1));
        }
        byte[] filterPixels = centre.filters() ? filterPixels(centre) : null;
        return new Result(section, started, flood(section), filterPixels, shadePixels(centre), distancePixels(near));
    }

    /** One byte per block, laid out like the light pixels (x fastest, then y, then z); null when nothing casts. */
    private byte[] shadePixels(Cells.Snapshot snapshot) {
        if (snapshot.cells() == null) return null;
        byte[] pixels = new byte[4096];
        boolean any = false;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int shade = cells.get(snapshot.cells()[y << 8 | z << 4 | x]).shade();
                    if (shade == 0) continue;
                    pixels[(z * 16 + y) * 16 + x] = (byte) shade;
                    any = true;
                }
            }
        }
        return any ? pixels : null;
    }

    private byte[] filterPixels(Cells.Snapshot snapshot) {
        byte[] pixels = new byte[4096 * 4];
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    Cells.Cell cell = cells.get(snapshot.cells()[y << 8 | z << 4 | x]);
                    if (!cell.filters()) continue;
                    int at = ((z * 16 + y) * 16 + x) * 4;
                    pixels[at] = (byte) (cell.filter() >> 16);
                    pixels[at + 1] = (byte) (cell.filter() >> 8);
                    pixels[at + 2] = (byte) cell.filter();
                    pixels[at + 3] = (byte) 255;
                }
            }
        }
        return pixels;
    }

    /** The coloured light in one section, from every light block that can reach it; null when none can. */
    private byte[] flood(long section) {
        float strength = stacking;
        int reach = strength > 0 ? 2 : 1, wide = reach * 2 + 1;
        Cells.Snapshot[] near = new Cells.Snapshot[wide * wide * wide];
        boolean emits = false;
        for (int i = 0; i < near.length; i++) {
            near[i] = snapshots.get(SectionPos.offset(section,
                    i % wide - reach, i / (wide * wide) - reach, i / wide % wide - reach));
            emits |= near[i] != null && near[i].emits();
        }
        if (!emits) return null;
        Flood flood = strength > 0 ? stacked : plain;
        int halo = strength > 0 ? HALO_LIGHT : HALO_PLAIN, box = 16 + 2 * halo;
        // further out than this a light can neither reach the section nor help one that does
        int matters = strength > 0 ? LightStack.MAX_LEVEL + LightStack.RADIUS : 15;

        stack.clear();
        for (int i = 0; i < near.length; i++) {
            Cells.Snapshot snapshot = near[i];
            if (snapshot == null || !snapshot.emits()) continue;
            int ox = (i % wide - reach) * 16, oy = (i / (wide * wide) - reach) * 16, oz = (i / wide % wide - reach) * 16;
            for (short at : snapshot.emitters()) {
                int x = ox + (at & 15), y = oy + (at >> 8 & 15), z = oz + (at >> 4 & 15);
                if (outside(x) + outside(y) + outside(z) >= matters) continue;
                stack.add(x, y, z, cells.get(snapshot.cells()[at]).emission());
            }
        }

        IntOpenHashSet colors = new IntOpenHashSet();
        LongArrayList emitters = new LongArrayList();
        IntArrayList levels = new IntArrayList();
        int most = strength > 0 ? LightStack.MAX_BONUS : 0;
        for (int i = 0; i < stack.size(); i++) {
            int x = stack.x(i), y = stack.y(i), z = stack.z(i);
            int away = outside(x) + outside(y) + outside(z);
            // too far to reach the middle section, even with all the help it could get
            if (away >= Math.min(LightStack.MAX_LEVEL, stack.emission(i) + most)) continue;
            int level = stack.level(i, strength);
            if (away >= level) continue;
            int index = flood.index(x + halo, y + halo, z + halo);
            int color = cellAt(near, wide, reach, x, y, z).color();
            colors.add(color);
            emitters.add((long) color << 32 | index);
            levels.add(level);
        }
        if (colors.isEmpty()) return null;

        // lay the sections out as one box, as far as it goes
        Arrays.fill(region, (short) 0);
        for (int i = 0; i < near.length; i++) {
            short[] source = near[i] == null ? null : near[i].cells();
            if (source == null) continue;
            int ox = (i % wide - reach) * 16 + halo, oy = (i / (wide * wide) - reach) * 16 + halo;
            int oz = (i / wide % wide - reach) * 16 + halo;
            int x0 = Math.max(0, -ox), x1 = Math.min(16, box - ox);
            if (x0 >= x1) continue;
            for (int y = Math.max(0, -oy); y < Math.min(16, box - oy); y++) {
                for (int z = Math.max(0, -oz); z < Math.min(16, box - oz); z++) {
                    System.arraycopy(source, y << 8 | z << 4 | x0, region, flood.index(ox + x0, oy + y, oz + z), x1 - x0);
                }
            }
        }

        byte[] pixels = new byte[4096 * 4];
        Flood.CellSource source = (x, y, z) -> cells.get(region[(y * box + z) * box + x]);
        for (int color : colors) {
            flood.begin();
            for (int i = 0; i < emitters.size(); i++) {
                long emitter = emitters.getLong(i);
                if ((int) (emitter >>> 32) != color) continue;
                int index = (int) emitter;
                int y = index / (box * box), z = index / box % box, x = index % box;
                flood.seed(x, y, z, levels.getInt(i) * Flood.STEP);
            }
            flood.run(source);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int index = flood.index(x + halo, y + halo, z + halo);
                        int value = flood.levelAt(index);
                        if (value > 0) {
                            Flood.composite(pixels, ((z * 16 + y) * 16 + x) * 4, value, color, flood.tintAt(index));
                        }
                    }
                }
            }
        }
        return pixels;
    }

    /** The cell at a position counted from the middle section's corner. */
    private Cells.Cell cellAt(Cells.Snapshot[] near, int wide, int reach, int x, int y, int z) {
        Cells.Snapshot snapshot = near[((y >> 4) + reach) * wide * wide + ((z >> 4) + reach) * wide + (x >> 4) + reach];
        return cells.get(snapshot.cells()[(y & 15) << 8 | (z & 15) << 4 | x & 15]);
    }

    /** How far a coordinate, counted from the middle section's corner, is outside that section. */
    private static int outside(int v) {
        return v < 0 ? -v : v > 15 ? v - 15 : 0;
    }

    void close() {
        closed = true;
        worker.interrupt();
        light.delete();
        filter.delete();
        shade.delete();
        coarse.delete();
        dist.delete();
        slab.delete();
    }
}
