package org.pioneers.beta.mixin;

import net.minecraft.client.render.GameRenderer;
import org.pioneers.beta.client.Client;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Before the clouds: beta's fancy clouds leave the view stretched twelve times sideways. */
@Mixin(GameRenderer.class)
public class WorldOverlayMixin {
    @Inject(method = "renderFrame", at = @At(value = "INVOKE", shift = At.Shift.BEFORE,
            target = "Lnet/minecraft/client/render/WorldRenderer;renderClouds(F)V"))
    private void pioneers$lines(float tickDelta, long time, CallbackInfo info) {
        Client.world(tickDelta);
    }
}
