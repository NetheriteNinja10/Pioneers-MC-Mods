package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import org.pioneers.utility.mc.MainMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves, replaces or leaves out this part of the title. */
@Mixin(LogoRenderer.class)
public class LogoRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IFI)V", at = @At("HEAD"), cancellable = true)
    private void pioneers$start(GuiGraphicsExtractor graphics, int width, float alpha, int top, CallbackInfo ci) {
        if (MainMenu.logoStart(graphics)) ci.cancel();
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IFI)V", at = @At("RETURN"))
    private void pioneers$end(GuiGraphicsExtractor graphics, int width, float alpha, int top, CallbackInfo ci) {
        MainMenu.drawn(graphics);
    }
}
