package org.pioneers.beta.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.GameRenderer;
import org.pioneers.beta.Beta;
import org.pioneers.beta.dev.AutoTest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class FrameMixin {
    @Inject(method = "onFrameUpdate", at = @At("TAIL"))
    private void pioneers$frameDone(float tickDelta, CallbackInfo info) {
        Minecraft mc = Beta.minecraft();
        if (mc != null && AutoTest.active()) AutoTest.frame(mc);
    }
}
