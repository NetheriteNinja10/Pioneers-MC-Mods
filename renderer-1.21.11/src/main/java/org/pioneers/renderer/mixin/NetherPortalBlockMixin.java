package org.pioneers.renderer.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.pioneers.renderer.RenderConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalBlockMixin {
    /** A few embers drifting out of either face, on top of vanilla's motes. */
    @Inject(method = "animateTick", at = @At("TAIL"))
    private void pioneers$embers(BlockState state, Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!RenderConfig.settings.enabled || !RenderConfig.settings.netherPortalEffect || random.nextInt(4) != 0) return;
        boolean alongX = state.getValue(NetherPortalBlock.AXIS) == Direction.Axis.X;
        double side = random.nextBoolean() ? 1 : -1;
        double along = random.nextDouble();
        level.addParticle(ParticleTypes.REVERSE_PORTAL,
                pos.getX() + (alongX ? along : 0.5 + side * 0.18), pos.getY() + random.nextDouble(),
                pos.getZ() + (alongX ? 0.5 + side * 0.18 : along),
                alongX ? 0 : side * 0.03, (random.nextDouble() - 0.5) * 0.03, alongX ? side * 0.03 : 0);
    }
}
