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

    /** The square lies flat at a fixed height, so it is widened without moving it further away. */
    @Inject(method = "renderSun", at = @At("HEAD"))
    private void pioneers$bigSunStart(float alpha, com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
        pose.pushPose();
        float k = org.pioneers.renderer.sky.SkyState.disc(true);
        pose.scale(k, 1, k);
    }

    @Inject(method = "renderSun", at = @At("RETURN"))
    private void pioneers$bigSunEnd(float alpha, com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
        pose.popPose();
    }

    @Inject(method = "renderMoon", at = @At("HEAD"))
    private void pioneers$bigMoonStart(net.minecraft.world.level.MoonPhase phase, float alpha,
            com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
        pose.pushPose();
        float k = org.pioneers.renderer.sky.SkyState.disc(false);
        pose.scale(k, 1, k);
    }

    @Inject(method = "renderMoon", at = @At("RETURN"))
    private void pioneers$bigMoonEnd(net.minecraft.world.level.MoonPhase phase, float alpha,
            com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
        pose.popPose();
    }

    /** Only the overworld's sky draws these, so this is where the night sky is added to. */
    @Inject(method = "renderSunMoonAndStars", at = @At("RETURN"))
    private void pioneers$nightSky(CallbackInfo ci) {
        NightSky.draw();
    }
}
