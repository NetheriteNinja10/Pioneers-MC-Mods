package org.pioneers.beta.mixin;

import net.minecraft.client.render.chunk.ChunkBuilder;
import org.pioneers.beta.render.Renderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A chunk section the game rebuilds has changed in blocks or light: the light volume reads it again. */
@Mixin(ChunkBuilder.class)
public class ChunkRebuildMixin {
    @Shadow
    public int x;
    @Shadow
    public int z;

    @Inject(method = "rebuild", at = @At("TAIL"))
    private void pioneers$rebuilt(CallbackInfo info) {
        Renderer.chunkRebuilt(x, z);
    }
}
