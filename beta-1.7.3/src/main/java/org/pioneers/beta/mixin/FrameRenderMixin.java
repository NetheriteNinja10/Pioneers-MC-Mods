package org.pioneers.beta.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.GameRenderer;
import org.lwjgl.opengl.GL11;
import org.pioneers.beta.render.Post;
import org.pioneers.beta.render.Renderer;
import org.pioneers.beta.skin.PlayerModel;
import org.pioneers.beta.render.Scene;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class FrameRenderMixin {
    @Shadow
    private Minecraft client;

    @Inject(method = "renderFrame", at = @At("HEAD"))
    private void pioneers$frame(float tickDelta, long time, CallbackInfo info) {
        Scene.drawing = true;
        PlayerModel.delta = tickDelta;
        Renderer.frame(tickDelta);
    }

    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void pioneers$drawn(float tickDelta, long time, CallbackInfo info) {
        Scene.drawing = false;
    }

    /** the world is drawn smaller when it is to be scaled up */
    @Redirect(method = "renderFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glViewport(IIII)V", remap = false))
    private void pioneers$viewport(int x, int y, int width, int height) {
        int[] size = Post.viewport(width, height);
        GL11.glViewport(x, y, size[0], size[1]);
    }

    /** the clear before the hand: the world is finished and its depth still there */
    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glClear(I)V", ordinal = 1,
            remap = false))
    private void pioneers$post(float tickDelta, long time, CallbackInfo info) {
        Post.apply(tickDelta);
    }

    /** the hand is lit by the same two lights as entities */
    @Inject(method = "renderFirstPersonHand", at = @At("HEAD"))
    private void pioneers$hand(float tickDelta, int eye, CallbackInfo info) {
        if (Renderer.on() && client.camera != null) {
            Renderer.lights(Renderer.tint(client.camera.x, client.camera.y - 0.3, client.camera.z));
        }
    }
}
