package org.pioneers.utility.mc.mixin;

import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.pioneers.utility.mc.TrimTextures;
import org.pioneers.utility.mc.TrimAura;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.model.Model;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.pioneers.utility.mc.TrimTint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The custom trim colour: the trim is drawn from the palest material's picture and multiplied by the colour. */
@Mixin(EquipmentLayerRenderer.class)
abstract class EquipmentLayerRendererMixin {
    private static final String LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;"
            + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;"
            + "Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V";

    @ModifyVariable(method = LAYERS, at = @At("STORE"), ordinal = 0)
    private ArmorTrim pioneers$palest(ArmorTrim trim) {
        return trim == null ? null : TrimTint.palest(trim);
    }

    /**
     * The third model submitted is the trim: its colour (-1, none) is changed here, a picture of our own shades takes
     * the sprite's place, and the aura is submitted along with it.
     */
    @ModifyArgs(method = LAYERS, at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private void pioneers$trim(Args args, EquipmentClientInfo.LayerType layer, ResourceKey<?> asset, Model<?> model,
            Object state, ItemStack stack, PoseStack pose, SubmitNodeCollector collector, int light, Identifier skin, int outline,
            int order) {
        if (TrimTint.colour != 0) args.set(6, TrimTint.colour);
        TextureAtlasSprite sprite = args.get(7);
        if (TrimTint.look == null || sprite == null) return;
        Identifier name = sprite.contents().name();
        int[] shades = TrimTint.shades();
        Identifier own = shades == null ? null : TrimTextures.get(name, shades);
        if (own != null) {
            args.set(3, TrimTextures.solid(own));
            args.set(7, null);
        }
        aura(collector, args.get(0), args.get(1), args.get(2), name);
    }

    @SuppressWarnings("unchecked")
    private static <S> void aura(SubmitNodeCollector collector, Object model, Object state, PoseStack pose, Identifier sprite) {
        TrimAura.draw(collector, (Model<? super S>) model, (S) state, pose, sprite);
    }
}
