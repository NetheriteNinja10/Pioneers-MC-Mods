package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import org.pioneers.utility.mc.GlintLooks;
import org.pioneers.utility.mc.GlintTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemFeatureRenderer.class)
abstract class GlintItemsMixin {
    @Inject(method = "prepareMainSubmit", at = @At("HEAD"))
    private void pioneers$begin(ItemFeatureRenderer.Submit submit, CallbackInfo ci) {
        GlintLooks.begin(((GlintTag) (Object) submit).pioneers$glint());
    }

    @Inject(method = "prepareMainSubmit", at = @At("RETURN"))
    private void pioneers$end(ItemFeatureRenderer.Submit submit, CallbackInfo ci) {
        GlintLooks.end();
    }
}
