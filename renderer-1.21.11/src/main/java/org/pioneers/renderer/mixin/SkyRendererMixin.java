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
        if (org.pioneers.renderer.eventide.EventideSky.draw() || EndSky.draw()) ci.cancel();
    }

    /** Whichever sky Eventide's server chose, ours is drawn in the End sky's place, and without the End's flashes. */
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void pioneers$eventide(net.minecraft.client.multiplayer.ClientLevel level, float partialTick,
            net.minecraft.client.Camera camera, net.minecraft.client.renderer.state.SkyRenderState state, CallbackInfo ci) {
        if (!org.pioneers.renderer.eventide.Eventide.on()) return;
        state.skybox = net.minecraft.world.level.dimension.DimensionType.Skybox.END;
        state.endFlashIntensity = 0;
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
    /** A scene can turn the sun's path about the vertical; the shadows turn with it (SkyState). */
    @Inject(method = {"renderSunMoonAndStars", "renderSunriseAndSunset"}, at = @At("HEAD"))
    private void pioneers$turnSun(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) com.mojang.blaze3d.vertex.PoseStack pose) {
        pose.pushPose();
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(org.pioneers.renderer.scene.Scenes.heading()));
    }

    @Inject(method = {"renderSunMoonAndStars", "renderSunriseAndSunset"}, at = @At("RETURN"))
    private void pioneers$turnSunBack(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) com.mojang.blaze3d.vertex.PoseStack pose) {
        pose.popPose();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("RETURN"))
    private void pioneers$nightSky(CallbackInfo ci) {
        NightSky.draw();
    }
}
