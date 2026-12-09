package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import org.pioneers.renderer.post.Upscaler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderTarget.class)
public abstract class RenderTargetMixin {
    /**
     * Binding without a viewport relies on the one left by the previous target, which was the window's size for every
     * target. While the world is drawn smaller that no longer holds: the glow outline target stays window sized and
     * the main one is smaller, so each bind sets the viewport of its own target.
     */
    @Inject(method = "bindWrite", at = @At("RETURN"))
    private void pioneers$ownViewport(boolean setViewport, CallbackInfo ci) {
        if (!setViewport && Upscaler.redirect() != null) {
            RenderTarget self = (RenderTarget) (Object) this;
            GlStateManager._viewport(0, 0, self.viewWidth, self.viewHeight);
        }
    }
}
