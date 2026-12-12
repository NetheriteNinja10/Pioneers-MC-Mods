package org.pioneers.renderer.color;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Where the crying obsidian near the player is, for the glow the post pass draws around it. */
public final class Auras {
    public static final int MAX = 24;
    private static final double REACH = 32;
    private static List<BlockPos> blocks = List.of();
    private static ClientLevel scannedLevel;
    private static long scannedAt;

    private Auras() {
    }

    public static int count() {
        return org.pioneers.renderer.RenderConfig.settings.cryingAura ? blocks.size() : 0;
    }

    public static BlockPos get(int index) {
        return blocks.get(index);
    }

    /** Looks around again twice a second. */
    public static void update(ClientLevel level) {
        if (level == null || Minecraft.getInstance().player == null || !org.pioneers.renderer.RenderConfig.settings.cryingAura) {
            blocks = List.of();
            scannedLevel = null;
            return;
        }
        long now = System.nanoTime();
        if (level == scannedLevel && now - scannedAt < 500_000_000L) return;
        scannedLevel = level;
        scannedAt = now;
        BlockPos from = Minecraft.getInstance().player.blockPosition();
        List<BlockPos> found = new ArrayList<>();
        BlockPos.MutableBlockPos beside = new BlockPos.MutableBlockPos();
        for (int cx = (from.getX() >> 4) - 2; cx <= (from.getX() >> 4) + 2; cx++) {
            for (int cz = (from.getZ() >> 4) - 2; cz <= (from.getZ() >> 4) + 2; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = level.getChunk(cx, cz);
                for (int y = from.getY() - 32; y <= from.getY() + 32; y += 16) {
                    int index = chunk.getSectionIndex(y);
                    if (index < 0 || index >= chunk.getSectionsCount()) continue;
                    LevelChunkSection section = chunk.getSection(index);
                    if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(Blocks.CRYING_OBSIDIAN))) continue;
                    int bottom = (y >> 4) << 4;
                    for (int i = 0; i < 4096; i++) {
                        if (!section.getBlockState(i & 15, i >> 8, i >> 4 & 15).is(Blocks.CRYING_OBSIDIAN)) continue;
                        BlockPos at = new BlockPos((cx << 4) + (i & 15), bottom + (i >> 8), (cz << 4) + (i >> 4 & 15));
                        if (at.distSqr(from) > REACH * REACH) continue;
                        for (Direction side : Direction.values()) {
                            BlockPos pos = beside.setWithOffset(at, side);
                            BlockState state = level.getBlockState(pos);
                            if (!state.isSolidRender(level, pos)) {
                                found.add(at);
                                break;
                            }
                        }
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(at -> at.distSqr(from)));
        blocks = found.size() > MAX ? List.copyOf(found.subList(0, MAX)) : found;
    }
}
