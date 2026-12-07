package org.pioneers.utility.mc.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.pioneers.utility.mc.Optimizers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    /** no more munching once the food is done */
    @Redirect(method = "updateUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;onUseTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void pioneers$quietWhenFinished(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!Optimizers.finishedEating(entity)) stack.onUseTick(level, entity, remaining);
    }
}
