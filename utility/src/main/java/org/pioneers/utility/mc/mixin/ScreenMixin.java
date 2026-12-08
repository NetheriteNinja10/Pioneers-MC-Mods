package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.pioneers.utility.core.Hud;
import org.pioneers.utility.mc.McCanvas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// the title screen has its own copy of the method
@Mixin({Screen.class, TitleScreen.class})
abstract class ScreenMixin {
    /** behind the main menu and the screens shown outside a world, such as connecting to a server */
    @Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
    private void pioneers$background(GuiGraphics graphics, float delta, CallbackInfo ci) {
        if (Hud.background(new McCanvas(graphics))) ci.cancel();
    }
}
