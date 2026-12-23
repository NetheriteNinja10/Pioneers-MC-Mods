package org.pioneers.beta.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A scripted test keeps the game running while its window is in the background. */
@Mixin(Minecraft.class)
public class AutoTestPauseMixin {
    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void pioneers$keepRunning(CallbackInfo info) {
        if (System.getProperty("pioneers.beta.autotest") != null) info.cancel();
    }
}
