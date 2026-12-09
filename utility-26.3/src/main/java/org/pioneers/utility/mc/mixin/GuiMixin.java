package org.pioneers.utility.mc.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.mc.ItemLooks;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.pioneers.utility.mc.GuiHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class GuiMixin {
    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void pioneers$crosshair(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (GuiHooks.crosshair(graphics)) ci.cancel();
    }

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void pioneers$border(GuiGraphicsExtractor graphics, int x, int y, DeltaTracker delta, Player player, ItemStack item,
            int seed, CallbackInfo ci) {
        ItemLooks.slot(graphics, item, x, y, true);
    }

    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void pioneers$effects(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (GuiHooks.hideEffects()) ci.cancel();
    }
}
