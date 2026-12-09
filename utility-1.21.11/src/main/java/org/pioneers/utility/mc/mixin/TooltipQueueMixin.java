package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphics;
import org.objectweb.asm.Opcodes;
import org.pioneers.utility.mc.ItemLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
abstract class TooltipQueueMixin {
    @Inject(method = "setTooltipForNextFrameInternal", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/gui/GuiGraphics;deferredTooltip:Ljava/lang/Runnable;"))
    private void pioneers$queued(CallbackInfo ci) {
        ItemLooks.queued();
    }
}
