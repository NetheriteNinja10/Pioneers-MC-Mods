package org.pioneers.utility.mc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.GlintTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemFeatureRenderer.class)
abstract class GlintItemsMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/"
            + "ItemRenderer;renderItem(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;II[ILjava/util/List;"
            + "Lnet/minecraft/client/renderer/rendertype/RenderType;"
            + "Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"))
    private void pioneers$glint(ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay, int[] tints, List<BakedQuad> quads, RenderType type, ItemStackRenderState.FoilType foil,
            Operation<Void> original, @Local SubmitNodeStorage.ItemSubmit submit) {
        GlintLooks.begin(((GlintTag) (Object) submit).pioneers$glint());
        original.call(context, pose, buffers, light, overlay, tints, quads, type, foil);
        GlintLooks.end();
    }
}
