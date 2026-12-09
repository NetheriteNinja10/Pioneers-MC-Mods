package org.pioneers.renderer.mixin;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Armour trim glows: the third model submitted by renderLayers is the trim, and takes a brighter light. */
@Mixin(EquipmentLayerRenderer.class)
public abstract class EquipmentLayerRendererMixin {
    @ModifyArg(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
            at = @At(value = "INVOKE", ordinal = 2,
                    target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"),
            index = 4)
    private int pioneers$trimLight(int packedLight) {
        RenderConfig.Data config = RenderConfig.settings;
        if (!PioneersRenderer.enabled() || !config.trimGlow || config.trimGlowStrength <= 0) return packedLight;
        float s = Math.min(1f, config.trimGlowStrength);
        int block = Math.round(LightTexture.block(packedLight) + (15 - LightTexture.block(packedLight)) * s);
        int sky = Math.round(LightTexture.sky(packedLight) + (15 - LightTexture.sky(packedLight)) * s);
        return LightTexture.pack(block, sky);
    }
}
