package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.pioneers.utility.core.Hud;
import org.pioneers.utility.mc.McCanvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenMixin {
    /** behind the main menu and the screens shown outside a world, such as connecting to a server */
    @Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
    private void pioneers$background(GuiGraphicsExtractor graphics, float delta, CallbackInfo ci) {
        if (Hud.background(new McCanvas(graphics))) ci.cancel();
    }
}
