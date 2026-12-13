package org.pioneers.renderer.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.pioneers.renderer.color.ColorLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void pioneers$frameStart(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer,
            LightTexture lightTexture, Matrix4f frustum, Matrix4f projection, CallbackInfo ci) {
        org.pioneers.renderer.dev.Perf.frame(net.minecraft.client.Minecraft.getInstance());
        org.pioneers.renderer.PioneersRenderer.glCheck("level start (before us)");
        org.pioneers.renderer.post.PostProcessor.setProjection(projection);
        ColorLighting.frameStart(camera, delta.getGameTimeDeltaPartialTick(false));
        org.pioneers.renderer.PioneersRenderer.glCheck("after ColorLighting.frameStart");
    }

    /** The glow outlines are those of the last real frame, which would not turn with a reprojected picture. */
    @Inject(method = "doEntityOutline", at = @At("HEAD"), cancellable = true)
    private void pioneers$noOutlineOnGenerated(CallbackInfo ci) {
        if (org.pioneers.renderer.post.TemporalFrames.generatedFrame()) ci.cancel();
    }

    @Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
    private void pioneers$endSky(CallbackInfo ci) {
        if (org.pioneers.renderer.sky.EndSky.draw()) ci.cancel();
    }

    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "renderSky", at = @At("HEAD"), argsOnly = true)
    private boolean pioneers$skyInBossFog(boolean foggy) {
        return foggy && !org.pioneers.renderer.sky.EndSky.throughBossFog();
    }

    @Inject(method = "renderSky", at = @At("RETURN"))
    private void pioneers$nightSky(CallbackInfo ci) {
        org.pioneers.renderer.sky.NightSky.draw();
    }

    @org.spongepowered.asm.mixin.injection.ModifyConstant(method = "renderSky", constant = @org.spongepowered.asm.mixin.injection.Constant(floatValue = 30.0F))
    private float pioneers$bigSun(float size) {
        return org.pioneers.renderer.sky.SkyState.disc(size, true);
    }

    @org.spongepowered.asm.mixin.injection.ModifyConstant(method = "renderSky", constant = @org.spongepowered.asm.mixin.injection.Constant(floatValue = 20.0F))
    private float pioneers$bigMoon(float size) {
        return org.pioneers.renderer.sky.SkyState.disc(size, false);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void pioneers$frameEnd(CallbackInfo ci) {
        org.pioneers.renderer.PioneersRenderer.glCheck("level end");
        ColorLighting.frameEnd();
    }
}
