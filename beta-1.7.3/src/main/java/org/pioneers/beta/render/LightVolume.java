package org.pioneers.beta.render;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/**
 * The world around the player as the shaders see it: three textures of 256x128x256 blocks that wrap round, filled a
 * chunk column at a time. What stops light, the game's own sky and block light, and the coloured block light.
 */
final class LightVolume {
    static final int SIZE = 256, HEIGHT = 128, SLOTS = SIZE / 16;
    /** how far from the player, in chunks, columns are kept */
    static final int REACH = 7;
    static final byte OPEN = 0, FULL = (byte) 255, HALF = (byte) 200, LEAVES = (byte) 160, WATER = 40;
    private static final int PAD = LightStack.MAX_LEVEL, BOX = 16 + 2 * PAD;

    private static final class Slot {
        boolean loaded;
        int cx, cz;
        /** of the chunk's blocks and light when last read */
        long hash;
        final byte[] occupancy = new byte[16 * 16 * HEIGHT];
        List<LightStack.Light> lights = List.of();
        /** whether the colour texture holds anything here */
        boolean coloured;
        /** the same for the processor, 0xAARRGGBB in the order (z, y, x), for lighting entities */
        int[] colours;
    }

    final int occupancy;
    final int levels;
    final int colour;
    private final Slot[] slots = new Slot[SLOTS * SLOTS];
    private final Set<Long> dirty = new LinkedHashSet<>();
    private final Set<Long> colourDirty = new LinkedHashSet<>();
    private final ByteBuffer occupancyData = BufferUtils.createByteBuffer(16 * HEIGHT * 16);
    private final ByteBuffer levelData = BufferUtils.createByteBuffer(16 * HEIGHT * 16 * 2);
    private final ByteBuffer colourData = BufferUtils.createByteBuffer(16 * HEIGHT * 16 * 4);
    private final byte[] sky = new byte[18 * 18 * HEIGHT], block = new byte[18 * 18 * HEIGHT];
    private final boolean[] solid = new boolean[18 * 18 * HEIGHT];
    private final int[] flood = new int[BOX * BOX * HEIGHT];
    private final byte[] mixed = new byte[BOX * BOX * HEIGHT * 4];
    private final int[][] buckets = new int[PAD + 1][];
    private final int[] bucketSize = new int[PAD + 1];
    private float stacking = -1;

    LightVolume() {
        occupancy = Gl.texture3d(GL30.GL_R8, GL11.GL_RED, SIZE, HEIGHT, SIZE, false);
        levels = Gl.texture3d(GL30.GL_RG8, GL30.GL_RG, SIZE, HEIGHT, SIZE, true);
        colour = Gl.texture3d(GL11.GL_RGBA8, GL11.GL_RGBA, SIZE, HEIGHT, SIZE, true);
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot();
    }

    void delete() {
        GL11.glDeleteTextures(occupancy);
        GL11.glDeleteTextures(levels);
        GL11.glDeleteTextures(colour);
    }

    void markDirty(int cx, int cz) {
        dirty.add(key(cx, cz));
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    private Slot slot(int cx, int cz) {
        return slots[(cz & SLOTS - 1) * SLOTS + (cx & SLOTS - 1)];
    }

    private boolean holds(Slot slot, int cx, int cz) {
        return slot.loaded && slot.cx == cx && slot.cz == cz;
    }

    /** brings the columns round the player up to date, giving up for this frame after a few milliseconds */
    void update(World world, int playerX, int playerZ, float wantedStacking, boolean wantColour) {
        int pcx = playerX >> 4, pcz = playerZ >> 4;
        if (wantedStacking != stacking) {
            stacking = wantedStacking;
            for (Slot s : slots) if (s.loaded && !s.lights.isEmpty()) markColour(s.cx, s.cz);
        }
        for (int dz = -REACH; dz <= REACH; dz++) {
            for (int dx = -REACH; dx <= REACH; dx++) {
                Slot s = slot(pcx + dx, pcz + dz);
                if (!holds(s, pcx + dx, pcz + dz)) {
                    // what is there belongs somewhere else: the shaders must not see it meanwhile
                    if (s.loaded) clear(s);
                    dirty.add(key(pcx + dx, pcz + dz));
                }
            }
        }
        long end = System.nanoTime() + 2_000_000L;
        for (var it = dirty.iterator(); it.hasNext(); ) {
            long key = it.next();
            int cx = (int) (key >> 32), cz = (int) key;
            if (Math.abs(cx - pcx) > REACH || Math.abs(cz - pcz) > REACH) {
                it.remove();
                continue;
            }
            if (!world.isPosLoaded(cx * 16, 64, cz * 16)) continue; // try again once it is there
            it.remove();
            column(world, cx, cz);
            if (System.nanoTime() > end) break;
        }
        if (!wantColour) return;
        end = System.nanoTime() + 2_000_000L;
        for (var it = colourDirty.iterator(); it.hasNext(); ) {
            long key = it.next();
            it.remove();
            int cx = (int) (key >> 32), cz = (int) key;
            if (Math.abs(cx - pcx) > REACH || Math.abs(cz - pcz) > REACH || !holds(slot(cx, cz), cx, cz)) continue;
            colourColumn(cx, cz);
            if (System.nanoTime() > end) break;
        }
    }

    /** for a test or a screenshot: everything now */
    boolean busy() {
        return !dirty.isEmpty() || !colourDirty.isEmpty();
    }

    private void markColour(int cx, int cz) {
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) colourDirty.add(key(cx + dx, cz + dz));
        }
    }

    private void clear(Slot s) {
        s.loaded = false;
        s.lights = List.of();
        s.coloured = false;
        fill(occupancyData, 16 * HEIGHT * 16);
        upload(occupancy, GL11.GL_RED, s.cx, s.cz, occupancyData);
        fill(levelData, 16 * HEIGHT * 16 * 2);
        upload(levels, GL30.GL_RG, s.cx, s.cz, levelData);
        fill(colourData, 16 * HEIGHT * 16 * 4);
        upload(colour, GL11.GL_RGBA, s.cx, s.cz, colourData);
    }

    private static void fill(ByteBuffer buffer, int size) {
        buffer.clear();
        while (buffer.position() < size) buffer.put((byte) 0);
        buffer.flip();
    }

    private static void upload(int texture, int format, int cx, int cz, ByteBuffer data) {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + 7);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        Gl.unpack();
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, (cx & SLOTS - 1) * 16, 0, (cz & SLOTS - 1) * 16, 16, HEIGHT, 16, format,
                GL11.GL_UNSIGNED_BYTE, data);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static byte occupancyOf(int id) {
        if (id == 0) return OPEN;
        if (id == 8 || id == 9) return WATER;
        if (id == 18) return LEAVES;
        if (id == 44 || id == 26 || id == 60) return id == 60 ? FULL : HALF; // slabs and beds
        Block b = Block.BLOCKS[id];
        return b != null && Block.BLOCKS_OPAQUE[id] && b.isFullCube() ? FULL : OPEN;
    }

    private void column(World world, int cx, int cz) {
        Slot s = slot(cx, cz);
        boolean held = holds(s, cx, cz);
        boolean lit = held && !s.lights.isEmpty();
        Chunk chunk = world.getChunk(cx, cz);
        // beta rebuilds sections all the time with nothing changed, and reading a column is not free
        long hash = Arrays.hashCode(chunk.blocks) * 31L * 31L + Arrays.hashCode(chunk.skyLight.bytes) * 31L
                + Arrays.hashCode(chunk.blockLight.bytes);
        if (held && s.hash == hash) return;
        s.hash = hash;
        int shapes = held ? Arrays.hashCode(s.occupancy) : 0;
        List<LightStack.Light> lights = new ArrayList<>();
        // the column and one block round it, so solid blocks can take their open neighbours' light
        for (int z = 0; z < 18; z++) {
            for (int x = 0; x < 18; x++) {
                boolean inside = x > 0 && x < 17 && z > 0 && z < 17;
                int wx = cx * 16 + x - 1, wz = cz * 16 + z - 1;
                for (int y = 0; y < HEIGHT; y++) {
                    int i = (z * 18 + x) * HEIGHT + y;
                    int id = inside ? chunk.getBlockId(x - 1, y, z - 1) : world.getBlockId(wx, y, wz);
                    byte occ = occupancyOf(id);
                    solid[i] = occ == FULL;
                    int skyLevel = inside ? chunk.getLight(LightType.SKY, x - 1, y, z - 1) : world.getBrightness(LightType.SKY, wx, y, wz);
                    int blockLevel = inside ? chunk.getLight(LightType.BLOCK, x - 1, y, z - 1)
                            : world.getBrightness(LightType.BLOCK, wx, y, wz);
                    sky[i] = (byte) skyLevel;
                    block[i] = (byte) blockLevel;
                    if (inside) {
                        s.occupancy[((z - 1) * HEIGHT + y) * 16 + x - 1] = occ;
                        int colourOf = id == 0 ? 0 : Emitters.colour(id);
                        if (colourOf != 0 && Block.BLOCKS_LIGHT_LUMINANCE[id] > 0) {
                            lights.add(new LightStack.Light(wx, y, wz, Block.BLOCKS_LIGHT_LUMINANCE[id], colourOf));
                        }
                    }
                }
            }
        }
        occupancyData.clear();
        levelData.clear();
        for (int z = 1; z < 17; z++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 1; x < 17; x++) {
                    occupancyData.put(s.occupancy[((z - 1) * HEIGHT + y) * 16 + x - 1]);
                    int i = (z * 18 + x) * HEIGHT + y;
                    int skyLevel = sky[i], blockLevel = block[i];
                    if (solid[i]) {
                        int[] sides = {i - 18 * HEIGHT, i + 18 * HEIGHT, i - HEIGHT, i + HEIGHT, y > 0 ? i - 1 : i,
                                y < HEIGHT - 1 ? i + 1 : i};
                        for (int n : sides) {
                            skyLevel = Math.max(skyLevel, sky[n]);
                            blockLevel = Math.max(blockLevel, block[n]);
                        }
                    }
                    levelData.put((byte) (skyLevel * 17)).put((byte) (blockLevel * 17));
                }
            }
        }
        occupancyData.flip();
        levelData.flip();
        upload(occupancy, GL11.GL_RED, cx, cz, occupancyData);
        upload(levels, GL30.GL_RG, cx, cz, levelData);
        s.loaded = true;
        s.cx = cx;
        s.cz = cz;
        List<LightStack.Light> before = s.lights;
        s.lights = lights;
        // a light added or taken, or a block that moved in some light's way, changes the colour round about
        if (held && shapes == Arrays.hashCode(s.occupancy) && lights.equals(before)) return;
        boolean near = lit || !lights.isEmpty();
        for (int dz = -2; dz <= 2 && !near; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                Slot other = slot(cx + dx, cz + dz);
                near |= holds(other, cx + dx, cz + dz) && !other.lights.isEmpty();
            }
        }
        if (near) markColour(cx, cz);
    }

    private void colourColumn(int cx, int cz) {
        Slot s = slot(cx, cz);
        List<LightStack.Light> around = new ArrayList<>();
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                Slot other = slot(cx + dx, cz + dz);
                if (holds(other, cx + dx, cz + dz)) around.addAll(other.lights);
            }
        }
        int x0 = cx * 16 - PAD, z0 = cz * 16 - PAD;
        LightStack stack = new LightStack(around);
        List<LightStack.Light> seeds = new ArrayList<>();
        for (LightStack.Light l : around) {
            if (l.x() < x0 || l.x() >= x0 + BOX || l.z() < z0 || l.z() >= z0 + BOX) continue;
            int level = stack.level(l, stacking);
            // only those that can reach this column
            int away = Math.max(0, Math.max(cx * 16 - l.x(), l.x() - (cx * 16 + 15)))
                    + Math.max(0, Math.max(cz * 16 - l.z(), l.z() - (cz * 16 + 15)));
            if (level > away) seeds.add(new LightStack.Light(l.x(), l.y(), l.z(), level, l.colour()));
        }
        if (seeds.isEmpty()) {
            if (!s.coloured) return;
            fill(colourData, 16 * HEIGHT * 16 * 4);
            upload(colour, GL11.GL_RGBA, cx, cz, colourData);
            s.coloured = false;
            return;
        }
        int low = HEIGHT, high = 0;
        for (LightStack.Light l : seeds) {
            low = Math.min(low, Math.max(0, l.y() - l.level()));
            high = Math.max(high, Math.min(HEIGHT - 1, l.y() + l.level()));
        }
        Arrays.fill(mixed, (byte) 0);
        List<Integer> colours = new ArrayList<>();
        for (LightStack.Light l : seeds) if (!colours.contains(l.colour())) colours.add(l.colour());
        for (int c : colours) flood(seeds, c, x0, z0, low, high);

        colourData.clear();
        for (int z = 0; z < 16; z++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < 16; x++) {
                    int i = ((z + PAD) * BOX + x + PAD) * HEIGHT + y;
                    int r = mixed[i * 4] & 255, g = mixed[i * 4 + 1] & 255, b = mixed[i * 4 + 2] & 255, a = mixed[i * 4 + 3] & 255;
                    if (s.occupancy[(z * HEIGHT + y) * 16 + x] == FULL) {
                        // as with the game's light: a solid block takes its brightest open neighbour's
                        int[] sides = {i - BOX * HEIGHT, i + BOX * HEIGHT, i - HEIGHT, i + HEIGHT, y > 0 ? i - 1 : i,
                                y < HEIGHT - 1 ? i + 1 : i};
                        for (int n : sides) {
                            r = Math.max(r, mixed[n * 4] & 255);
                            g = Math.max(g, mixed[n * 4 + 1] & 255);
                            b = Math.max(b, mixed[n * 4 + 2] & 255);
                            a = Math.max(a, mixed[n * 4 + 3] & 255);
                        }
                    }
                    colourData.put((byte) r).put((byte) g).put((byte) b).put((byte) a);
                }
            }
        }
        colourData.flip();
        upload(colour, GL11.GL_RGBA, cx, cz, colourData);
        s.coloured = true;
        if (s.colours == null) s.colours = new int[16 * 16 * HEIGHT];
        for (int i = 0; i < s.colours.length; i++) {
            int r = colourData.get(i * 4) & 255, g = colourData.get(i * 4 + 1) & 255, b = colourData.get(i * 4 + 2) & 255;
            s.colours[i] = (colourData.get(i * 4 + 3) & 255) << 24 | r << 16 | g << 8 | b;
        }
    }

    /** the coloured light at a block, 0xAARRGGBB with A its brightness; 0 for none */
    int colourAt(int x, int y, int z) {
        Slot s = slot(x >> 4, z >> 4);
        if (!holds(s, x >> 4, z >> 4) || !s.coloured || s.colours == null) return 0;
        return s.colours[((z & 15) * HEIGHT + y) * 16 + (x & 15)];
    }

    /** whether something solid stands between a point and the light */
    boolean blocked(double x, double y, double z, float dx, float dy, float dz, int reach) {
        for (float t = 0.4f; t < reach; t += 0.4f) {
            int by = (int) Math.floor(y + dy * t);
            if (by >= HEIGHT || by < 0) return false;
            if (at((int) Math.floor(x + dx * t), by, (int) Math.floor(z + dz * t)) == FULL) return true;
        }
        return false;
    }

    /** what stops light at a place in the box; unknown columns are open */
    private byte at(int wx, int y, int wz) {
        Slot s = slot(wx >> 4, wz >> 4);
        if (!holds(s, wx >> 4, wz >> 4)) return OPEN;
        return s.occupancy[((wz & 15) * HEIGHT + y) * 16 + (wx & 15)];
    }

    /** block light style flood fill from one colour's lights, mixed in by keeping the brightest of each channel */
    private void flood(List<LightStack.Light> seeds, int colourOf, int x0, int z0, int low, int high) {
        Arrays.fill(flood, 0);
        Arrays.fill(bucketSize, 0);
        for (LightStack.Light l : seeds) {
            if (l.colour() == colourOf) raise(((l.z() - z0) * BOX + l.x() - x0) * HEIGHT + l.y(), l.level());
        }
        for (int level = PAD; level > 0; level--) {
            for (int n = 0; n < bucketSize[level]; n++) {
                int i = buckets[level][n];
                if (flood[i] != level) continue;
                int y = i % HEIGHT, x = i / HEIGHT % BOX, z = i / HEIGHT / BOX;
                if (x > 0) spread(i - HEIGHT, x - 1, y, z, x0, z0, level);
                if (x < BOX - 1) spread(i + HEIGHT, x + 1, y, z, x0, z0, level);
                if (z > 0) spread(i - BOX * HEIGHT, x, y, z - 1, x0, z0, level);
                if (z < BOX - 1) spread(i + BOX * HEIGHT, x, y, z + 1, x0, z0, level);
                if (y > low) spread(i - 1, x, y - 1, z, x0, z0, level);
                if (y < high) spread(i + 1, x, y + 1, z, x0, z0, level);
            }
        }
        // past 15 a stacked light is no brighter, it only reaches further
        for (int x = PAD - 1; x <= PAD + 16; x++) {
            for (int z = PAD - 1; z <= PAD + 16; z++) {
                for (int y = low; y <= high; y++) {
                    int i = (z * BOX + x) * HEIGHT + y;
                    int value = Math.min(flood[i], 15);
                    if (value == 0) continue;
                    max(i * 4, (colourOf >> 16 & 255) * value / 15);
                    max(i * 4 + 1, (colourOf >> 8 & 255) * value / 15);
                    max(i * 4 + 2, (colourOf & 255) * value / 15);
                    max(i * 4 + 3, value * 17);
                }
            }
        }
    }

    private void max(int at, int value) {
        if (value > (mixed[at] & 255)) mixed[at] = (byte) value;
    }

    private void spread(int to, int x, int y, int z, int x0, int z0, int level) {
        if (flood[to] >= level - 1) return;
        byte occ = at(x0 + x, y, z0 + z);
        if (occ == FULL) return;
        raise(to, level - (occ == WATER ? 3 : 1));
    }

    private void raise(int i, int level) {
        if (level <= 0 || flood[i] >= level) return;
        flood[i] = level;
        int[] bucket = buckets[level];
        if (bucket == null) bucket = buckets[level] = new int[1024];
        if (bucketSize[level] == bucket.length) bucket = buckets[level] = Arrays.copyOf(bucket, bucket.length * 2);
        bucket[bucketSize[level]++] = i;
    }
}
