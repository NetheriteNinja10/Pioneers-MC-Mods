package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.pioneers.renderer.post.Upscaler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    /** While the world is drawn at a smaller size, everything that asks for the main target gets the smaller one. */
    @Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void pioneers$smallerTarget(CallbackInfoReturnable<RenderTarget> cir) {
        RenderTarget small = Upscaler.redirect();
        if (small != null) cir.setReturnValue(small);
    }
}
