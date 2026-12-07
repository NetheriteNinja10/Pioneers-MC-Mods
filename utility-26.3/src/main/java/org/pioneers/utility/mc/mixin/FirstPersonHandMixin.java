package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.pioneers.utility.core.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void pioneers$before(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, float partial,
            float xRot, InteractionHand hand, float attack, ItemStack stack, float height, PoseStack pose,
            SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.pushPose();
        if (stack.is(Items.SHIELD) && player.avatarRenderState != null) {
            Config.View view = Config.data.view;
            boolean blocking = player.avatarRenderState.isUsingItem && player.avatarRenderState.useItemHand == hand;
            pose.translate(0, blocking ? view.shieldBlockingHeight : view.shieldHeight, 0);
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void pioneers$after(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, float partial,
            float xRot, InteractionHand hand, float attack, ItemStack stack, float height, PoseStack pose,
            SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
