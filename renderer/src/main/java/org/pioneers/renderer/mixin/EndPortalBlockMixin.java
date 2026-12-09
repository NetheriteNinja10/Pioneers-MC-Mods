package org.pioneers.renderer.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.pioneers.renderer.RenderConfig;
import org.pioneers.renderer.sky.EndPortalShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EndPortalBlock.class)
public abstract class EndPortalBlockMixin {
    /** Skips the share of ticks the particle setting asks for, which thins vanilla's smoke and our sparks alike. */
    @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
    private void pioneers$fewer(BlockState state, Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        float share = RenderConfig.settings.endPortalParticles;
        if (share < 1f && random.nextFloat() >= share) ci.cancel();
    }

    /** Sparks drawn up out of the portal, on top of vanilla's smoke. */
    @Inject(method = "animateTick", at = @At("TAIL"))
    private void pioneers$sparks(BlockState state, Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!EndPortalShader.wanted()) return;
        for (int i = 0; i < 3; i++) {
            level.addParticle(ParticleTypes.REVERSE_PORTAL, pos.getX() + random.nextDouble(), pos.getY() + 0.8,
                    pos.getZ() + random.nextDouble(), 0, 0.04 + random.nextDouble() * 0.08, 0);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.END_ROD, pos.getX() + random.nextDouble(), pos.getY() + 0.8,
                    pos.getZ() + random.nextDouble(), 0, 0.03 + random.nextDouble() * 0.05, 0);
        }
    }
}
