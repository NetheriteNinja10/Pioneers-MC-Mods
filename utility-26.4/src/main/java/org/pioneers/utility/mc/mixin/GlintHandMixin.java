package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class GlintHandMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"))
    private void pioneers$begin(CallbackInfo ci) {
        GlintLooks.begin(GlintLooks.inHand());
    }

    @Inject(method = "submitHandsWithItems", at = @At("RETURN"))
    private void pioneers$end(CallbackInfo ci) {
        GlintLooks.end();
    }
}
