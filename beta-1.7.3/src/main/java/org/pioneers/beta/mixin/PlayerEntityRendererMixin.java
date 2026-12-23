package org.pioneers.beta.mixin;

import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.model.ModelPart;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import org.pioneers.beta.Beta;
import org.pioneers.beta.avatar.Avatars;
import org.pioneers.beta.avatar.Draw;
import org.pioneers.beta.skin.PlayerModel;
import org.pioneers.beta.skin.Skins;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin extends LivingEntityRendererAccess {
    @Shadow
    private BipedEntityModel bipedModel;

    @Unique
    private PlayerModel pioneers$wide;
    @Unique
    private PlayerModel pioneers$slim;

    @Unique
    private void pioneers$use(String name) {
        if (pioneers$wide == null) {
            pioneers$wide = new PlayerModel(false);
            pioneers$slim = new PlayerModel(true);
        }
        PlayerModel chosen = name != null && Skins.slim(name) ? pioneers$slim : pioneers$wide;
        bipedModel = chosen;
        model = chosen;
    }

    @Inject(method = "render(Lnet/minecraft/entity/player/PlayerEntity;DDDFF)V", at = @At("HEAD"))
    private void pioneers$model(PlayerEntity player, double x, double y, double z, float yaw, float tickDelta, CallbackInfo info) {
        pioneers$use(player.name);
        PlayerModel.own = player == Beta.minecraft().player;
        PlayerModel.delta = tickDelta;
    }

    @Inject(method = "render(Lnet/minecraft/entity/player/PlayerEntity;DDDFF)V", at = @At("RETURN"))
    private void pioneers$done(PlayerEntity player, double x, double y, double z, float yaw, float tickDelta, CallbackInfo info) {
        PlayerModel.own = false;
    }

    /** the armour the avatar hides */
    @Inject(method = "bindTexture(Lnet/minecraft/entity/player/PlayerEntity;IF)Z", at = @At("HEAD"), cancellable = true)
    private void pioneers$armour(PlayerEntity player, int slot, float tickDelta, CallbackInfoReturnable<Boolean> info) {
        if (player == Beta.minecraft().player && slot >= 0 && slot < 4
                && Avatars.hides(new String[]{"helmet", "chestplate", "leggings", "boots"}[slot])) {
            info.setReturnValue(false);
        }
    }

    /** a block worn on the head */
    @Redirect(method = "renderMore(Lnet/minecraft/entity/player/PlayerEntity;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;getArmorStack(I)Lnet/minecraft/item/ItemStack;"))
    private ItemStack pioneers$headBlock(PlayerInventory inventory, int slot) {
        return inventory.player == Beta.minecraft().player && Avatars.hides("helmet") ? null : inventory.getArmorStack(slot);
    }

    @Redirect(method = "renderMore(Lnet/minecraft/entity/player/PlayerEntity;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;getSelectedItem()Lnet/minecraft/item/ItemStack;"))
    private ItemStack pioneers$heldItem(PlayerInventory inventory) {
        return inventory.player == Beta.minecraft().player && Avatars.hides("held_items") ? null : inventory.getSelectedItem();
    }

    @Redirect(method = "renderMore(Lnet/minecraft/entity/player/PlayerEntity;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/model/BipedEntityModel;renderCape(F)V"))
    private void pioneers$cape(BipedEntityModel model, float scale) {
        if (!PlayerModel.own || !Avatars.hides("cape")) model.renderCape(scale);
    }

    @Inject(method = "renderHand", at = @At("HEAD"))
    private void pioneers$handModel(CallbackInfo info) {
        pioneers$use(Beta.minecraft().player == null ? null : Beta.minecraft().player.name);
    }

    @Inject(method = "renderHand", at = @At("TAIL"))
    private void pioneers$sleeve(CallbackInfo info) {
        PlayerModel chosen = (PlayerModel) bipedModel;
        if (!Avatars.hides("right_sleeve")) PlayerModel.follow(chosen.rightSleeve, chosen.rightArm, 0.0625f);
        Draw.arm(chosen, 0.0625f, PlayerModel.delta);
    }

    @Redirect(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelPart;render(F)V"))
    private void pioneers$ownArm(ModelPart arm, float scale) {
        if (!Avatars.hides("right_arm")) arm.render(scale);
    }
}
