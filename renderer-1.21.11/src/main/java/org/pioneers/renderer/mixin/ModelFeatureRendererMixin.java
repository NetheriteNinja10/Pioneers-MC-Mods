package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.pioneers.renderer.color.EntityShapes;
import org.pioneers.renderer.color.ShadowState;
import org.pioneers.renderer.trim.TrimGlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelFeatureRenderer.class)
public abstract class ModelFeatureRendererMixin {
    @Inject(method = "renderModel", at = @At("HEAD"))
    private void pioneers$begin(SubmitNodeStorage.ModelSubmit<?> submit, RenderType type, VertexConsumer consumer,
            OutlineBufferSource outline, MultiBufferSource.BufferSource crumbling, CallbackInfo ci) {
        // the glow copy of a trim must not also count as parts of the wearer's shadow
        if (!TrimGlow.is(type) && submit.state() instanceof ShadowState state) state.pioneers$begin();
    }

    @Inject(method = "renderModel", at = @At("RETURN"))
    private void pioneers$end(SubmitNodeStorage.ModelSubmit<?> submit, RenderType type, VertexConsumer consumer,
            OutlineBufferSource outline, MultiBufferSource.BufferSource crumbling, CallbackInfo ci) {
        EntityShapes.end();
    }
}
