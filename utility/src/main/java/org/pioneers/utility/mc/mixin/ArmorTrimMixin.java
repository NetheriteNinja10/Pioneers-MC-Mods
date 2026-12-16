package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.pioneers.utility.mc.TrimAura;
import org.pioneers.utility.mc.TrimTextures;
import org.pioneers.utility.mc.TrimTint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom trims: armor of an item group the player has set up is drawn with its trim coloured, shaded or aglow. */
@Mixin(HumanoidArmorLayer.class)
abstract class ArmorTrimMixin {
    /** the trim picture of the piece being drawn, and the one made of shades of our own that replaces it */
    @Unique private ResourceLocation pioneers$sprite, pioneers$shaded;

    /** only the game's own drawing of a piece is followed by the aura, however often the trim is drawn besides */
    @Inject(method = "renderArmorPiece", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderTrim(Lnet/minecraft/core/Holder;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;Lnet/minecraft/client/model/HumanoidModel;Z)V"))
    private void pioneers$aura(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
            LivingEntity entity, EquipmentSlot slot, int light, net.minecraft.client.model.HumanoidModel<?> model, CallbackInfo ci) {
        TrimAura.draw(pose, buffers, model, pioneers$sprite);
    }

    @Inject(method = "renderArmorPiece", at = @At("HEAD"))
    private void pioneers$begin(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
            LivingEntity entity, EquipmentSlot slot, int light, net.minecraft.client.model.HumanoidModel<?> model, CallbackInfo ci) {
        TrimTint.begin(entity, slot);
    }

    @Inject(method = "renderArmorPiece", at = @At("RETURN"))
    private void pioneers$end(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
            LivingEntity entity, EquipmentSlot slot, int light, net.minecraft.client.model.HumanoidModel<?> model, CallbackInfo ci) {
        TrimTint.colour = 0;
        TrimTint.look = null;
    }

    @Redirect(method = "renderTrim", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureAtlas;getSprite(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"))
    private TextureAtlasSprite pioneers$palest(TextureAtlas atlas, ResourceLocation sprite) {
        pioneers$sprite = sprite;
        int[] shades = TrimTint.shades();
        pioneers$shaded = shades == null ? null : TrimTextures.get(sprite, shades);
        return atlas.getSprite(TrimTint.colour == 0 ? sprite : TrimTint.palest(sprite));
    }

    @Redirect(method = "renderTrim", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource;getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer pioneers$ownTexture(MultiBufferSource buffers, RenderType type) {
        return buffers.getBuffer(pioneers$shaded == null ? type : RenderType.armorCutoutNoCull(pioneers$shaded));
    }

    @Redirect(method = "renderTrim", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;wrap(Lcom/mojang/blaze3d/vertex/VertexConsumer;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer pioneers$tint(TextureAtlasSprite sprite, VertexConsumer to) {
        // a picture of our own is not part of the atlas, so the model's coordinates are left as they are
        VertexConsumer wrapped = pioneers$shaded != null ? to : sprite.wrap(to);
        return TrimTint.colour == 0 ? wrapped : TrimTint.tinted(wrapped, TrimTint.colour);
    }
}
