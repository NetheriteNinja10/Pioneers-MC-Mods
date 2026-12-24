package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.pioneers.renderer.color.ColorLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    /** The second boolean asks for the sky, which a boss's fog turns off. */
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "renderLevel", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private boolean pioneers$skyInBossFog(boolean sky) {
        return sky || org.pioneers.renderer.sky.EndSky.throughBossFog();
    }

    /** The glow outlines are those of the last real frame, which would not turn with a reprojected picture. */
    @Inject(method = "doEntityOutline", at = @At("HEAD"), cancellable = true)
    private void pioneers$noOutlineOnGenerated(CallbackInfo ci) {
        if (org.pioneers.renderer.post.TemporalFrames.generatedFrame()) ci.cancel();
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void pioneers$frameStart(GraphicsResourceAllocator allocator, DeltaTracker delta, boolean outline, Camera camera,
            Matrix4f modelView, Matrix4f projection, Matrix4f culling, GpuBufferSlice fog, Vector4f fogColour,
            boolean sky, CallbackInfo ci) {
        org.pioneers.renderer.dev.Perf.frame(net.minecraft.client.Minecraft.getInstance());
        org.pioneers.renderer.PioneersRenderer.glCheck("level start (before us)");
        org.pioneers.renderer.post.PostProcessor.setProjection(projection);
        org.pioneers.renderer.post.PostProcessor.setFog(fogColour);
        org.pioneers.renderer.eventide.Eventide.frame(net.minecraft.client.Minecraft.getInstance().level, camera.position());
        ColorLighting.frameStart(camera, delta.getGameTimeDeltaPartialTick(false));
        org.pioneers.renderer.far.Far.frame(net.minecraft.client.Minecraft.getInstance().level, camera.position());
        org.pioneers.renderer.color.EntityShapes.level(true);
        org.pioneers.renderer.PioneersRenderer.glCheck("after ColorLighting.frameStart");
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void pioneers$frameEnd(CallbackInfo ci) {
        org.pioneers.renderer.PioneersRenderer.glCheck("level end");
        org.pioneers.renderer.color.EntityShapes.level(false);
        ColorLighting.frameEnd();
    }
}
