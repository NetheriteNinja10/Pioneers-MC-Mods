package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.SplashRenderer;
import org.pioneers.utility.mc.MainMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves, replaces or leaves out this part of the title. */
@Mixin(SplashRenderer.class)
public class SplashRendererMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void pioneers$start(GuiGraphicsExtractor graphics, int width, Font font, float alpha, CallbackInfo ci) {
        if (MainMenu.splashStart(graphics)) ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void pioneers$end(GuiGraphicsExtractor graphics, int width, Font font, float alpha, CallbackInfo ci) {
        MainMenu.drawn(graphics);
    }
}
