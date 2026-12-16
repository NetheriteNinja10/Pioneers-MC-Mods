package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.mc.TrimTint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the trim drawing whose armor piece it is, for the custom trim colour. */
@Mixin(HumanoidArmorLayer.class)
abstract class ArmorTrimMixin {
    @Inject(method = "renderArmorPiece", at = @At("HEAD"))
    private void pioneers$begin(com.mojang.blaze3d.vertex.PoseStack pose, SubmitNodeCollector collector, ItemStack stack,
            EquipmentSlot slot, int light, HumanoidRenderState state, CallbackInfo ci) {
        TrimTint.begin(state, stack);
    }

    @Inject(method = "renderArmorPiece", at = @At("RETURN"))
    private void pioneers$end(com.mojang.blaze3d.vertex.PoseStack pose, SubmitNodeCollector collector, ItemStack stack,
            EquipmentSlot slot, int light, HumanoidRenderState state, CallbackInfo ci) {
        TrimTint.colour = 0;
        TrimTint.look = null;
    }
}
