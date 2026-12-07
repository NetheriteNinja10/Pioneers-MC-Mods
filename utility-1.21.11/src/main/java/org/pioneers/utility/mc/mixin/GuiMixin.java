package org.pioneers.utility.mc.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.pioneers.utility.mc.GuiHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void pioneers$crosshair(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        if (GuiHooks.crosshair(graphics)) ci.cancel();
    }

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void pioneers$effects(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        if (GuiHooks.hideEffects()) ci.cancel();
    }
}
