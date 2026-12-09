package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.ItemInHandRenderer;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class GlintHandMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void pioneers$begin(CallbackInfo ci) {
        GlintLooks.begin(GlintLooks.inHand());
    }

    @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
    private void pioneers$end(CallbackInfo ci) {
        GlintLooks.end();
    }
}
