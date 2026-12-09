package org.pioneers.renderer.mixin;

import net.minecraft.client.renderer.SkyRenderer;
import org.pioneers.renderer.sky.EndSky;
import org.pioneers.renderer.sky.NightSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
    private void pioneers$endSky(CallbackInfo ci) {
        if (EndSky.draw()) ci.cancel();
    }

    /** Only the overworld's sky draws these, so this is where the night sky is added to. */
    @Inject(method = "renderSunMoonAndStars", at = @At("RETURN"))
    private void pioneers$nightSky(CallbackInfo ci) {
        NightSky.draw();
    }
}
