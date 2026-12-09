package org.pioneers.utility.mc.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.pioneers.utility.mc.GlintLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** items in inventories and the hotbar are your own to colour */
@Mixin(GuiGraphics.class)
abstract class GuiItemGlintMixin {
    private static final String DRAW = "renderItem(Lnet/minecraft/world/entity/LivingEntity;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V";

    @Inject(method = DRAW, at = @At("HEAD"))
    private void pioneers$begin(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, int offset,
            CallbackInfo ci) {
        GlintLooks.begin(GlintLooks.inScreens());
    }

    @Inject(method = DRAW, at = @At("RETURN"))
    private void pioneers$end(LivingEntity entity, Level level, ItemStack stack, int x, int y, int seed, int offset,
            CallbackInfo ci) {
        GlintLooks.end();
    }
}
