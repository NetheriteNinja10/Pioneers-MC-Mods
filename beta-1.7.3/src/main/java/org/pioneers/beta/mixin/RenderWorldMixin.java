package org.pioneers.beta.mixin;

import net.minecraft.client.render.WorldRenderer;
import org.pioneers.beta.render.Renderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The chunk lists are drawn through the renderer's shaders. */
@Mixin(WorldRenderer.class)
public class RenderWorldMixin {
    @Inject(method = "renderLastChunks", at = @At("HEAD"))
    private void pioneers$begin(int layer, double tickDelta, CallbackInfo info) {
        Renderer.beginTerrain(tickDelta);
    }

    @Inject(method = "renderLastChunks", at = @At("RETURN"))
    private void pioneers$end(int layer, double tickDelta, CallbackInfo info) {
        Renderer.endTerrain();
    }
}
