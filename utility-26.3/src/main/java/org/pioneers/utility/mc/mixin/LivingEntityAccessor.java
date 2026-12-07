package org.pioneers.utility.mc.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("useItem")
    void pioneers$setUseItem(ItemStack stack);

    @Accessor("useItemRemaining")
    void pioneers$setUseItemRemaining(int ticks);
}
