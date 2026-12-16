package org.pioneers.renderer.mixin;

import org.pioneers.renderer.far.Far;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Voxy closes its database here: our reader must be out of it first. */
@Mixin(targets = "me.cortex.voxy.commonImpl.VoxyCommon", remap = false)
public abstract class VoxyCommonMixin {
    @Inject(method = "shutdownInstance", at = @At("HEAD"), remap = false)
    private static void pioneers$closing(CallbackInfo ci) {
        Far.voxyClosing();
    }
}
