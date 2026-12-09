package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.mc.Holder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    /** after the model's display transform, before it is centred: scaling here keeps the item where it is */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private void pioneers$size(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        Config.View view = Config.data.view;
        if (!view.itemSizes || view.sizes.isEmpty() || context == ItemDisplayContext.GUI
                || context == ItemDisplayContext.FIXED || context == ItemDisplayContext.HEAD) return;
        if (!context.firstPerson()) {
            if (context == ItemDisplayContext.GROUND) {
                if (!view.sizesDropped) return;
            } else if (!view.sizesThirdPerson || Holder.entity == null
                    || !view.sizesWho.allows(Holder.entity == Minecraft.getInstance().player)) {
                return;
            }
        }
        Float scale = org.pioneers.utility.core.ItemGroups.size(view.sizes, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (scale != null) pose.scale(scale, scale, scale);
    }
}
