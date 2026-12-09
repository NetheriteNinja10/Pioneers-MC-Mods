package org.pioneers.utility.mc.mixin;

import net.minecraft.client.particle.ParticleEngine;
import org.pioneers.utility.core.Panorama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The panorama taker can leave the particles out of its six pictures. */
@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
    @Inject(method = "extract", at = @At("HEAD"), cancellable = true)
    private void pioneers$noneInPanoramas(net.minecraft.client.renderer.state.level.ParticlesRenderState state, net.minecraft.client.renderer.culling.Frustum frustum, net.minecraft.client.Camera camera, float partial, CallbackInfo ci) {
        if (Panorama.hideParticles()) ci.cancel();
    }
}
