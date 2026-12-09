package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.opengl.GlProgram;
import org.pioneers.renderer.color.ColorLighting;
import org.pioneers.renderer.sky.EndPortalShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Program ids are reused once a program is closed, so forget what was learnt about it. */
@Mixin(GlProgram.class)
public abstract class GlProgramMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void pioneers$forget(CallbackInfo ci) {
        int program = ((GlProgram) (Object) this).getProgramId();
        ColorLighting.forget(program);
        EndPortalShader.forget(program);
    }
}
