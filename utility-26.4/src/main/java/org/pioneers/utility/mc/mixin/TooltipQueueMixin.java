package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.objectweb.asm.Opcodes;
import org.pioneers.utility.mc.ItemLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
abstract class TooltipQueueMixin {
    @Inject(method = "setTooltipForNextFrameInternal(Lnet/minecraft/client/gui/Font;Ljava/util/List;II"
            + "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;"
            + "Lnet/minecraft/resources/Identifier;ZI)V", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;deferredTooltip:Ljava/lang/Runnable;"))
    private void pioneers$queued(CallbackInfo ci) {
        ItemLooks.queued();
    }
}
