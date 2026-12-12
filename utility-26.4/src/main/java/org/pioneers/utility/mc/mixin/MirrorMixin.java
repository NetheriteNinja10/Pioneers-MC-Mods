package org.pioneers.utility.mc.mixin;

import net.minecraft.client.Minecraft;
import org.pioneers.utility.mc.MirrorView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MirrorMixin {
    /** the mirror's view is drawn before the frame's own is gathered, into the same target */
    @Inject(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;update(Lnet/minecraft/client/DeltaTracker;)V"))
    private void pioneers$mirror(boolean advance, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (advance) MirrorView.capture(mc.gameRenderer, mc.getDeltaTracker());
    }
}
