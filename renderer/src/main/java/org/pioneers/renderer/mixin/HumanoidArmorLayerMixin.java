package org.pioneers.renderer.mixin;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Armor trims glow: their light is pulled towards full brightness by the trimGlow setting. */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    private static final String TRIM_ARGS = "(Lnet/minecraft/core/Holder;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;";

    /** NeoForge adds a renderTrim overload taking a plain Model next to the HumanoidModel one. */
    @ModifyVariable(method = {
            "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/HumanoidModel;Z)V",
            "renderTrim" + TRIM_ARGS + "Lnet/minecraft/client/model/Model;Z)V"
    }, at = @At("HEAD"), argsOnly = true)
    private int pioneers$trimLight(int packedLight) {
        RenderConfig.Data config = RenderConfig.settings;
        if (!PioneersRenderer.enabled() || !config.trimGlow || config.trimGlowStrength <= 0) return packedLight;
        float s = Math.min(1f, config.trimGlowStrength);
        int block = Math.round(LightTexture.block(packedLight) + (15 - LightTexture.block(packedLight)) * s);
        int sky = Math.round(LightTexture.sky(packedLight) + (15 - LightTexture.sky(packedLight)) * s);
        return LightTexture.pack(block, sky);
    }
}
