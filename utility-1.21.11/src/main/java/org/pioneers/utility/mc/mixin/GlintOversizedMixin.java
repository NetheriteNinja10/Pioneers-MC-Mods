package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.render.pip.OversizedItemRenderer;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OversizedItemRenderer.class)
abstract class GlintOversizedMixin {
    @Inject(method = "renderToTexture", at = @At("HEAD"))
    private void pioneers$begin(CallbackInfo ci) {
        GlintLooks.begin(GlintLooks.inScreens());
    }

    @Inject(method = "renderToTexture", at = @At("RETURN"))
    private void pioneers$end(CallbackInfo ci) {
        GlintLooks.end();
    }
}
