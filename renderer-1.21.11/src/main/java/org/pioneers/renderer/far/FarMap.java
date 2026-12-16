package org.pioneers.renderer.far;

import java.nio.FloatBuffer;
import java.util.BitSet;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL45;
import org.lwjgl.system.MemoryUtil;

/**
 * The height of the highest block in every 4 by 4 column around the player, 8 km across. It wraps around: a column's
 * place in it never changes, and columns that fall out of reach are forgotten as the player travels. Render thread only.
 */
final class FarMap {
    static final int SIZE = 2048, CELL = 4, TILE = 64, TILES = SIZE / TILE;
    static final short UNKNOWN = Short.MIN_VALUE;

    private final short[] heights = new short[SIZE * SIZE];
    /** Columns read from a loaded chunk, which are newer than anything Voxy has. */
    private final BitSet live = new BitSet(SIZE * SIZE);
    private final BitSet dirty = new BitSet(TILES * TILES);
    private final FloatBuffer staging = MemoryUtil.memAllocFloat(TILE * TILE);
    final int texture;
    /** The lowest cell the map covers, in cells. */
    int originX, originZ;
    private boolean placed;
    /** Set when any height has changed since it was last asked. */
    boolean changed;

    FarMap() {
        java.util.Arrays.fill(heights, UNKNOWN);
        texture = GL45.glCreateTextures(GL11.GL_TEXTURE_2D);
        GL45.glTextureStorage2D(texture, 1, GL30.GL_R16F, SIZE, SIZE);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL45.glTextureParameteri(texture, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        dirty.set(0, TILES * TILES);
    }

    /** Keeps the map around the player: it moves in steps of 512 blocks. */
    void follow(int cameraCellX, int cameraCellZ) {
        int step = 128;
        int x = Math.floorDiv(cameraCellX, step) * step - SIZE / 2, z = Math.floorDiv(cameraCellZ, step) * step - SIZE / 2;
        if (!placed) {
            placed = true;
            originX = x;
            originZ = z;
            return;
        }
        // only once well off centre, so walking to and fro over a step does not keep forgetting the edges
        if (Math.abs(cameraCellX - originX - SIZE / 2) < step + step / 2
                && Math.abs(cameraCellZ - originZ - SIZE / 2) < step + step / 2) return;
        for (int cx = originX; cx < originX + SIZE; cx++) {
            if (cx >= x && cx < x + SIZE) continue;
            for (int i = 0; i < SIZE; i++) forget((i << 11) | (cx & SIZE - 1));
        }
        for (int cz = originZ; cz < originZ + SIZE; cz++) {
            if (cz >= z && cz < z + SIZE) continue;
            for (int i = 0; i < SIZE; i++) forget(((cz & SIZE - 1) << 11) | i);
        }
        originX = x;
        originZ = z;
    }

    private void forget(int index) {
        live.clear(index);
        if (heights[index] == UNKNOWN) return;
        heights[index] = UNKNOWN;
        touch(index);
    }

    private void touch(int index) {
        dirty.set((index >> 11) / TILE * TILES + (index & SIZE - 1) / TILE);
        changed = true;
    }

    private boolean covers(int cellX, int cellZ) {
        return placed && cellX >= originX && cellX < originX + SIZE && cellZ >= originZ && cellZ < originZ + SIZE;
    }

    void set(int cellX, int cellZ, short height, boolean fromChunk) {
        if (!covers(cellX, cellZ)) return;
        int index = ((cellZ & SIZE - 1) << 11) | (cellX & SIZE - 1);
        if (fromChunk) live.set(index);
        else if (live.get(index)) return;
        if (heights[index] == height) return;
        heights[index] = height;
        touch(index);
    }

    /** The height at a block position, or {@link #UNKNOWN}. */
    short at(int blockX, int blockZ) {
        int cx = Math.floorDiv(blockX, CELL), cz = Math.floorDiv(blockZ, CELL);
        if (!covers(cx, cz)) return UNKNOWN;
        return heights[((cz & SIZE - 1) << 11) | (cx & SIZE - 1)];
    }

    /** Sends a few changed tiles to the graphics card. */
    void upload(int most) {
        int tile = dirty.nextSetBit(0);
        if (tile < 0) return;
        GL11.glPixelStorei(GL12.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        for (int n = 0; tile >= 0 && n < most; n++, tile = dirty.nextSetBit(tile + 1)) {
            dirty.clear(tile);
            int x = tile % TILES * TILE, z = tile / TILES * TILE;
            staging.clear();
            for (int row = 0; row < TILE; row++) {
                int from = ((z + row) << 11) + x;
                for (int i = 0; i < TILE; i++) staging.put(heights[from + i] == UNKNOWN ? -10000f : heights[from + i]);
            }
            staging.flip();
            GL45.glTextureSubImage2D(texture, 0, x, z, TILE, TILE, GL11.GL_RED, GL11.GL_FLOAT, staging);
        }
    }

    void close() {
        GL11.glDeleteTextures(texture);
        MemoryUtil.memFree(staging);
    }
}
