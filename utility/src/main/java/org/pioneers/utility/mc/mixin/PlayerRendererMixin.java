package org.pioneers.utility.mc.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import org.pioneers.utility.core.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    @Inject(method = "getArmPose", at = @At("RETURN"), cancellable = true)
    private static void pioneers$shieldDelay(AbstractClientPlayer player, InteractionHand hand,
            CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        // a shield only blocks after 5 ticks; optionally show it raised only from then on
        if (Config.data.fixes.shieldDelay && cir.getReturnValue() == HumanoidModel.ArmPose.BLOCK && !player.isBlocking()) {
            cir.setReturnValue(HumanoidModel.ArmPose.ITEM);
        }
    }
}
