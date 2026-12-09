package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BakedQuad.MaterialInfo.class)
abstract class GlintQuadsMixin {
    @Inject(method = "itemGlintRenderType", at = @At("RETURN"), cancellable = true)
    private void pioneers$itemGlintRenderType(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false));
    }

    @Inject(method = "itemGlintSpecialRenderType", at = @At("RETURN"), cancellable = true)
    private void pioneers$itemGlintSpecialRenderType(CallbackInfoReturnable<RenderType> cir) {
        cir.setReturnValue(GlintLooks.swap(cir.getReturnValue(), false));
    }
}
