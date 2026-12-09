package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The game draws the six sides of a panorama without handing any of them to the graphics card, which Sodium
 * cannot cope with on Vulkan (it crashes waiting on work never sent). So send each side as it is drawn.
 */
@Mixin(Minecraft.class)
abstract class PanoramaCaptureMixin {
    @Inject(method = "grabPanoramixScreenshot", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/Screenshot;grab(Ljava/io/File;Ljava/lang/String;Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V"))
    private void pioneers$submitSide(CallbackInfoReturnable<?> ci) {
        RenderSystem.getDevice().createCommandEncoder().submit();
    }
}
