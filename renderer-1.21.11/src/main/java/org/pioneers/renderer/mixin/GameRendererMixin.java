package org.pioneers.renderer.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.pioneers.renderer.post.PostProcessor;
import org.pioneers.renderer.post.TemporalFrames;
import org.pioneers.renderer.post.Upscaler;
import org.pioneers.renderer.color.ColorLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /** From here the world is drawn into the smaller target when upscaling is on. */
    @Inject(method = "renderLevel", at = @At("HEAD"), cancellable = true)
    private void pioneers$scaleStart(DeltaTracker delta, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        // every other frame can be the last one turned to the new view, without drawing the world at all
        if (TemporalFrames.generate(minecraft, delta.getGameTimeDeltaPartialTick(false))) {
            ci.cancel();
            return;
        }
        Upscaler.begin(minecraft);
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void pioneers$handStart(CallbackInfo ci) {
        ColorLighting.handStart();
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void pioneers$handEnd(CallbackInfo ci) {
        ColorLighting.handEnd();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void pioneers$sceneStart(CallbackInfo ci) {
        org.pioneers.renderer.scene.Scenes.beginFrame();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void pioneers$sceneEnd(CallbackInfo ci) {
        org.pioneers.renderer.scene.Scenes.endFrame();
        org.pioneers.renderer.scene.Scenes.afterRender();
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void pioneers$sceneFov(net.minecraft.client.Camera camera, float partialTick, boolean useSetting,
                                   org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        // not the hand, which keeps its own field of view
        if (useSetting && org.pioneers.renderer.scene.Scenes.fov() > 0) {
            cir.setReturnValue(org.pioneers.renderer.scene.Scenes.fov());
        }
    }

    /** The hand pass clears depth; keep the world's first. */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V", shift = At.Shift.BEFORE))
    private void pioneers$depth(DeltaTracker delta, CallbackInfo ci) {
        org.pioneers.renderer.dev.Perf.mark(1);
        org.pioneers.renderer.far.FarGlow.render(Minecraft.getInstance(), Minecraft.getInstance().gameRenderer.getMainCamera());
        PostProcessor.captureDepth(Minecraft.getInstance());
    }

    /** After the world and the hand, before the interface. */
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void pioneers$post(DeltaTracker delta, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        org.pioneers.renderer.dev.Perf.mark(2);
        PostProcessor.render(minecraft, minecraft.gameRenderer.getMainCamera());
        Upscaler.finish(minecraft);
        TemporalFrames.capture(minecraft, minecraft.gameRenderer.getMainCamera());
        org.pioneers.renderer.dev.Perf.mark(3);
    }
}
