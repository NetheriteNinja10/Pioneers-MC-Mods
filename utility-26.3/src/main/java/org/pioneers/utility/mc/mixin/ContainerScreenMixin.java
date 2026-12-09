package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.pioneers.utility.mc.ItemLooks;
import org.pioneers.utility.mc.McCanvas;
import org.pioneers.utility.mc.Shulkers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A shulker box under the mouse shows what is in it instead of its tooltip. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Shadow
    protected Slot hoveredSlot;

    @Shadow
    @Final
    protected AbstractContainerMenu menu;

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void pioneers$border(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (slot.isActive()) ItemLooks.slot(graphics, slot.getItem(), slot.x, slot.y, false);
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void pioneers$shulker(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        Slot slot = Shulkers.forced >= 0 && Shulkers.forced < menu.slots.size() ? menu.slots.get(Shulkers.forced) : hoveredSlot;
        if (slot != null && menu.getCarried().isEmpty() && Shulkers.wanted(slot.getItem())) {
            graphics.nextStratum();
            Shulkers.draw(new McCanvas(graphics), slot.getItem(), mouseX, mouseY);
            ci.cancel();
        }
    }
}
