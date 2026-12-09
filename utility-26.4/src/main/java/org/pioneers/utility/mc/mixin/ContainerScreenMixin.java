package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.pioneers.utility.mc.McCanvas;
import org.pioneers.utility.mc.Shulkers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws what is in the shulker box under the mouse, over the whole screen. SlotWidgetMixin drops its tooltip. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Shadow
    @Final
    protected AbstractContainerMenu menu;

    @Shadow
    protected abstract SlotWidget getHoveredSlot();

    // the last thing both plain and recipe book screens draw
    @Inject(method = "extractCarriedItem", at = @At("TAIL"))
    private void pioneers$shulker(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        SlotWidget hovered = getHoveredSlot();
        Slot slot = Shulkers.forced >= 0 && Shulkers.forced < menu.slots.size() ? menu.slots.get(Shulkers.forced)
                : hovered == null ? null : hovered.slot();
        if (slot != null && menu.getCarried().isEmpty() && Shulkers.wanted(slot.getItem())) {
            graphics.nextStratum();
            Shulkers.draw(new McCanvas(graphics), slot.getItem(), graphics.mouseX(), graphics.mouseY());
        }
    }
}
