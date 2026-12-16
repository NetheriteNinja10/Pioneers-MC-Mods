package org.pioneers.renderer.mixin;

import org.pioneers.renderer.far.VoxyShaders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds our lighting to the shaders Voxy draws its distant terrain with, as they are read. */
@Mixin(targets = "me.cortex.voxy.client.core.gl.shader.ShaderLoader", remap = false)
public abstract class VoxyShaderLoaderMixin {
    @Inject(method = "parse", at = @At("RETURN"), cancellable = true, remap = false)
    private static void pioneers$patch(String id, CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(VoxyShaders.patch(id, cir.getReturnValue()));
    }
}
