package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlRenderPass;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import java.util.Collection;
import org.pioneers.renderer.color.ColorLighting;
import org.pioneers.renderer.sky.EndPortalShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hands the light data to each of the game's own programs as it is set up for drawing. */
@Mixin(GlCommandEncoder.class)
public abstract class GlCommandEncoderMixin {
    @Inject(method = "trySetup", at = @At("RETURN"))
    private void pioneers$apply(GlRenderPass pass, Collection<String> uniforms, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) return;
        GlRenderPipeline pipeline = ((GlRenderPassAccessor) pass).pioneers$pipeline();
        int program = pipeline.program().getProgramId();
        ColorLighting.apply(program);
        EndPortalShader.apply(pipeline.info().getVertexShader().getPath(), program);
    }
}
