package org.pioneers.utility.mc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.RawInput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow
    private double accumulatedDX;
    @Shadow
    private double accumulatedDY;
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private void onButton(long window, MouseButtonInfo button, int action) {
    }

    @Shadow
    private void onScroll(long window, double horizontal, double vertical) {
    }

    @Inject(method = "grabMouse", at = @At("TAIL"))
    private void pioneers$grab(CallbackInfo ci) {
        if (Config.data.fixes.rawInput && minecraft.mouseHandler.isMouseGrabbed()) RawInput.grab();
    }

    @Inject(method = "releaseMouse", at = @At("HEAD"))
    private void pioneers$release(CallbackInfo ci) {
        RawInput.release();
    }

    @Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
    private void pioneers$feed(CallbackInfo ci) {
        if (!RawInput.active()) return;
        long window = minecraft.getWindow().handle();
        for (RawInput.Button b = RawInput.nextButton(); b != null; b = RawInput.nextButton()) {
            if (b.button() < 0) onScroll(window, 0, b.wheel());
            else onButton(window, new MouseButtonInfo(b.button(), 0), b.down() ? 1 : 0);
        }
        int[] motion = RawInput.takeMotion();
        accumulatedDX += motion[0];
        accumulatedDY += motion[1];
    }
}
