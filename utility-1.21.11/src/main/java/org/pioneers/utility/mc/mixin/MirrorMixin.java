package org.pioneers.utility.mc.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.pioneers.utility.mc.MirrorView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class MirrorMixin {
    /** the mirror's view is drawn first, into the same target, so the frame's own world covers it again */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void pioneers$mirror(DeltaTracker delta, boolean tick, CallbackInfo ci) {
        MirrorView.capture((GameRenderer) (Object) this, delta);
    }
}
