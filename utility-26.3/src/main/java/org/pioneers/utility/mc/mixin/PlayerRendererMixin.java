package org.pioneers.utility.mc.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.pioneers.utility.core.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AvatarRenderer.class)
abstract class PlayerRendererMixin {
    @Inject(method = "getArmPose(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/world/entity/HumanoidArm;)"
            + "Lnet/minecraft/client/model/HumanoidModel$ArmPose;", at = @At("RETURN"), cancellable = true)
    private static void pioneers$shieldDelay(Avatar avatar, HumanoidArm arm,
            CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        // a shield only blocks after a short delay; optionally show it raised only from then on
        if (Config.data.fixes.shieldDelay && cir.getReturnValue() == HumanoidModel.ArmPose.BLOCK
                && avatar instanceof Player player && !player.isBlocking()) {
            cir.setReturnValue(HumanoidModel.ArmPose.ITEM);
        }
    }
}
