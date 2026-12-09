package org.pioneers.renderer.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.pioneers.renderer.post.PostProcessor;
import org.pioneers.renderer.color.ColorLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void pioneers$handStart(CallbackInfo ci) {
        ColorLighting.handStart();
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void pioneers$handEnd(CallbackInfo ci) {
        ColorLighting.handEnd();
    }

    /** The hand pass clears depth; keep the world's first. */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V", shift = At.Shift.BEFORE))
    private void pioneers$depth(DeltaTracker delta, CallbackInfo ci) {
        org.pioneers.renderer.dev.Perf.mark(1);
        PostProcessor.captureDepth(Minecraft.getInstance());
    }

    /** After the world and the hand, before the interface. */
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void pioneers$post(DeltaTracker delta, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        org.pioneers.renderer.dev.Perf.mark(2);
        PostProcessor.render(minecraft, minecraft.gameRenderer.getMainCamera());
        org.pioneers.renderer.dev.Perf.mark(3);
    }
}
