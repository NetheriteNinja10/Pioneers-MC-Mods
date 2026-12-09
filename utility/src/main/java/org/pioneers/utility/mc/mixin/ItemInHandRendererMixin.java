package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.Holder;
import org.pioneers.utility.mc.Optimizers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void pioneers$ownGlint(float partial, PoseStack pose, MultiBufferSource.BufferSource buffers,
            LocalPlayer player, int light, CallbackInfo ci) {
        GlintLooks.begin(GlintLooks.inHand());
    }

    @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
    private void pioneers$glintDone(float partial, PoseStack pose, MultiBufferSource.BufferSource buffers,
            LocalPlayer player, int light, CallbackInfo ci) {
        GlintLooks.end();
    }

    @Inject(method = "renderItem", at = @At("HEAD"))
    private void pioneers$before(LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        Holder.entity = entity;
        pose.pushPose();
        if (context.firstPerson() && stack.is(Items.SHIELD)) {
            Config.View view = Config.data.view;
            pose.translate(0, entity.isUsingItem() && entity.getUseItem() == stack ? view.shieldBlockingHeight
                    : view.shieldHeight, 0);
        }
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void pioneers$after(LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        pose.popPose();
        Holder.entity = null;
    }

    @Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isUsingItem()Z"))
    private boolean pioneers$finishedEating(AbstractClientPlayer player) {
        return player.isUsingItem() && !Optimizers.finishedEating(player);
    }
}
