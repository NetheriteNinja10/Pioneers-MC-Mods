package org.pioneers.utility.mc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.pioneers.utility.core.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The player list's signal bars as the ping in milliseconds. */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabMixin {
    /** a column is as much wider as a number is than the bars */
    @ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 13))
    private int pioneers$room(int room) {
        return Config.data.view.pingNumbers ? room + 16 : room;
    }

    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
    private void pioneers$number(GuiGraphicsExtractor graphics, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
        if (!Config.data.view.pingNumbers) return;
        ci.cancel();
        int ms = info.getLatency();
        String text = ms < 0 ? "?" : String.valueOf(Math.min(ms, 9999));
        int colour = ms < 0 ? 0xFFAAAAAA : ms < 100 ? 0xFF55FF55 : ms < 200 ? 0xFFFFFF55 : ms < 400 ? 0xFFFFAA00 : 0xFFFF5555;
        var font = Minecraft.getInstance().font;
        graphics.text(font, text, x + width - 1 - font.width(text), y, colour, true);
    }
}
