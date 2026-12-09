package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import org.pioneers.utility.mc.Shulkers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A shulker box with the preview shown needs no tooltip of its own. */
@Mixin(SlotWidget.class)
abstract class SlotWidgetMixin {
    @Shadow
    @Final
    private Slot slot;

    @Inject(method = "extractTooltipForNextRenderPass", at = @At("HEAD"), cancellable = true)
    private void pioneers$noTooltip(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (Shulkers.wanted(slot.getItem())) ci.cancel();
    }
}
