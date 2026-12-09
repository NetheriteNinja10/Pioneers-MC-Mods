package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class GlintAtlasMixin {
    @Inject(method = "renderItemToAtlas", at = @At("HEAD"))
    private void pioneers$begin(CallbackInfo ci) {
        GlintLooks.begin(GlintLooks.inScreens());
    }

    @Inject(method = "renderItemToAtlas", at = @At("RETURN"))
    private void pioneers$end(CallbackInfo ci) {
        GlintLooks.end();
    }
}
