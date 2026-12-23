package org.pioneers.renderer.color;

import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Block states boiled down to what light cares about, so the worker threads never touch the world.
 * The client thread adds entries; workers read the published array.
 */
public final class Cells {
    /**
     * @param closedFaces bit per {@link Direction} ordinal: light cannot cross that face
     * @param filter colour multiplier on entering, 0xFFFFFF for none
     * @param shade how much of the sun this cell blocks, 0 to 255 (leaves block part of it)
     */
    public record Cell(int emission, int color, int opacity, int closedFaces, int filter, int shade) {
        public boolean filters() {
            return filter != 0xFFFFFF;
        }
    }

    public static final Cell AIR = new Cell(0, 0, 0, 0, 0xFFFFFF, 0);

    /** One 16 block section; {@code cells} is null when it is all air. Indexed y, z, x. */
    public record Snapshot(short[] cells, boolean emits, boolean filters, short[] emitters) {
        public static final Snapshot EMPTY = new Snapshot(null, false, false, null);

        boolean sameAs(Snapshot other) {
            return Arrays.equals(cells, other.cells);
        }
    }

    private final Map<BlockState, Short> states = new IdentityHashMap<>();
    private final Map<Cell, Short> ids = new HashMap<>();
    private volatile Cell[] palette = {AIR};

    public Cells() {
        ids.put(AIR, (short) 0);
    }

    public Cell get(int index) {
        return palette[index];
    }

    /** Describe states afresh after a colour change. Old indices stay valid for snapshots still in use. */
    public void forgetStates() {
        states.clear();
    }

    public int index(BlockState state) {
        Short known = states.get(state);
        if (known != null) return known;
        Cell cell = describe(state);
        Short id = ids.get(cell);
        if (id == null) {
            Cell[] grown = Arrays.copyOf(palette, palette.length + 1);
            id = (short) palette.length;
            grown[id] = cell;
            palette = grown;
            ids.put(cell, id);
        }
        states.put(state, id);
        return id;
    }

    private static Cell describe(BlockState state) {
        Block block = state.getBlock();
        int emission = LightProps.emission(state);
        int color = emission > 0 ? LightProps.block(block).color() : 0;
        int opacity = 0;
        int closed = 0;
        try {
            opacity = state.getLightBlock();
            if (opacity < 15 && state.useShapeForLightOcclusion()) {
                for (Direction face : Direction.values()) {
                    var shape = state.getFaceOcclusionShape(face);
                    if (Block.isShapeFullBlock(shape) || Block.isFaceFull(shape, face)) closed |= 1 << face.ordinal();
                }
            }
        } catch (RuntimeException e) {
            // a modded block that needs a real world to answer: treat it as clear
        }
        int filter = LightProps.filter(block).color();
        int shade = opacity >= 15 ? 255 : block instanceof net.minecraft.world.level.block.LeavesBlock ? 150
                : filter != 0xFFFFFF ? 2 : 0; // 2: tinted glass, the shader looks its colour up
        if (shade == 0) shade = plant(state);
        return new Cell(emission, color, opacity, closed, filter, shade);
    }

    /**
     * Plants are two crossed planes, not blocks: they get codes of their own (below the 100 that casts a block's
     * shadow) and the shader tests the planes. 64: low plant, 70: fills the block's height, 76: top of a tall plant.
     */
    private static int plant(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof net.minecraft.world.level.block.WaterlilyBlock) return 0;
        if (block instanceof net.minecraft.world.level.block.DoublePlantBlock) {
            return state.getValue(net.minecraft.world.level.block.DoublePlantBlock.HALF)
                    == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? 70 : 76;
        }
        if (block instanceof net.minecraft.world.level.block.SugarCaneBlock) return 70;
        return block instanceof net.minecraft.world.level.block.VegetationBlock ? 64 : 0;
    }

    public Snapshot snapshot(LevelChunkSection section) {
        if (section.hasOnlyAir()) return Snapshot.EMPTY;
        short[] cells = new short[4096];
        boolean emits = false, filters = false, solid = false;
        BlockState previous = null;
        short previousId = 0;
        boolean previousEmits = false, previousFilters = false;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = section.getBlockState(x, y, z);
                    if (state != previous) {
                        previous = state;
                        previousId = (short) index(state);
                        Cell cell = palette[previousId];
                        previousEmits = cell.emission() > 0;
                        previousFilters = cell.filters();
                    }
                    cells[y << 8 | z << 4 | x] = previousId;
                    emits |= previousEmits;
                    filters |= previousFilters;
                    solid |= previousId != 0;
                }
            }
        }
        return solid ? new Snapshot(cells, emits, filters, emits ? emitters(cells) : null) : Snapshot.EMPTY;
    }

    /** Where the light blocks of a section are, so that nothing has to search for them again. */
    private short[] emitters(short[] cells) {
        it.unimi.dsi.fastutil.shorts.ShortArrayList found = new it.unimi.dsi.fastutil.shorts.ShortArrayList();
        for (int i = 0; i < cells.length; i++) {
            if (palette[cells[i]].emission() > 0) found.add((short) i);
        }
        return found.toShortArray();
    }
}
