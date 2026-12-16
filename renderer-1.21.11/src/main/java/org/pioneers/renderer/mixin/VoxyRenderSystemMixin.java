package org.pioneers.renderer.mixin;

import net.caffeinemc.mods.sodium.client.util.FogParameters;
import org.joml.Matrix4fc;
import org.pioneers.renderer.far.Far;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Learns the fog colour Voxy draws with, and lets go of its data before it closes. */
@Mixin(targets = "me.cortex.voxy.client.core.VoxyRenderSystem", remap = false)
public abstract class VoxyRenderSystemMixin {
    @Inject(method = "setupViewport", at = @At("HEAD"), remap = false)
    private void pioneers$fog(Matrix4fc projection, Matrix4fc modelView, FogParameters fog, double x, double y, double z,
            CallbackInfoReturnable<Object> cir) {
        Far.fog(fog.red(), fog.green(), fog.blue());
    }

    @Inject(method = "shutdown", at = @At("HEAD"), remap = false)
    private void pioneers$closing(CallbackInfo ci) {
        Far.voxyClosing();
    }
}
