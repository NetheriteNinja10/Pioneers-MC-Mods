package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import org.pioneers.utility.mc.ItemLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SlotWidget.class)
abstract class SlotBorderMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void pioneers$border(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        SlotWidget widget = (SlotWidget) (Object) this;
        Slot slot = widget.slot();
        if (slot.isActive()) ItemLooks.slot(graphics, slot.getItem(), widget.getX() + 1, widget.getY() + 1, false);
    }
}
