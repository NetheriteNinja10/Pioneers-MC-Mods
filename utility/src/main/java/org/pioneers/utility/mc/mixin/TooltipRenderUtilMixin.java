package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import org.pioneers.utility.mc.ItemLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TooltipRenderUtil.class)
abstract class TooltipRenderUtilMixin {
    @Inject(method = "renderTooltipBackground", at = @At("HEAD"), cancellable = true)
    private static void pioneers$background(GuiGraphics graphics, int x, int y, int width, int height, int z,
            CallbackInfo ci) {
        if (ItemLooks.background(graphics, x, y, width, height, z)) ci.cancel();
    }
}
