package org.pioneers.utility.mc.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.pioneers.utility.mc.Optimizers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Inject(method = "stopUsingItem", at = @At("HEAD"))
    private void pioneers$remember(CallbackInfo ci) {
        if (((LocalPlayer) (Object) this).isUsingItem()) Optimizers.stoppedUsing();
    }

    @Redirect(method = "onSyncedDataUpdated", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;startUsingItem(Lnet/minecraft/world/InteractionHand;)V"))
    private void pioneers$ignoreStaleStart(LocalPlayer self, InteractionHand hand) {
        if (!Optimizers.staleStart()) self.startUsingItem(hand);
    }

    @Redirect(method = "onSyncedDataUpdated", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;stopUsingItem()V"))
    private void pioneers$ignoreStaleStop(LocalPlayer self) {
        if (!Optimizers.staleStop(self.getTicksUsingItem())) self.stopUsingItem();
    }
}
