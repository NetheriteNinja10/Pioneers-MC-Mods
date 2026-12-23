package org.pioneers.beta.mixin;

import net.minecraft.client.gui.hud.InGameHud;
import org.pioneers.beta.client.Client;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void pioneers$hud(float tickDelta, boolean screenOpen, int mouseX, int mouseY, CallbackInfo info) {
        Client.hud(screenOpen);
    }

    /** the third picture the HUD draws is the crosshair, after the hotbar and its selection */
    @Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/minecraft/client/gui/hud/InGameHud;drawTexture(IIIIII)V"))
    private void pioneers$crosshair(InGameHud hud, int x, int y, int u, int v, int width, int height) {
        if (!Client.crosshair()) hud.drawTexture(x, y, u, v, width, height);
    }
}
