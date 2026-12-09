package org.pioneers.utility.mc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelPartFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.GlintTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelPartFeatureRenderer.class)
abstract class GlintPartsMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/"
            + "ItemRenderer;getFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "Lnet/minecraft/client/renderer/rendertype/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer pioneers$glint(MultiBufferSource buffers, RenderType type, boolean solid, boolean foil,
            Operation<VertexConsumer> original, @Local SubmitNodeStorage.ModelPartSubmit submit) {
        GlintLooks.begin(((GlintTag) (Object) submit).pioneers$glint());
        VertexConsumer out = original.call(buffers, type, solid, foil);
        GlintLooks.end();
        return out;
    }
}
