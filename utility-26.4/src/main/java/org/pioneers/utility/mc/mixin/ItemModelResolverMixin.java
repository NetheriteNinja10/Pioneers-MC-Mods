package org.pioneers.utility.mc.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.mc.ItemInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
abstract class ItemModelResolverMixin {
    @Inject(method = "updateForTopItem", at = @At("RETURN"))
    private void pioneers$remember(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context, Level level,
            ItemOwner owner, int seed, CallbackInfo ci) {
        LivingEntity holder = owner instanceof LivingEntity living ? living : null;
        ((ItemInfo) state).pioneers$set(pioneers$scale(stack, context, holder), holder);
    }

    @Unique
    private static float pioneers$scale(ItemStack stack, ItemDisplayContext context, LivingEntity holder) {
        Config.View view = Config.data.view;
        if (!view.itemSizes || view.sizes.isEmpty() || context == ItemDisplayContext.GUI
                || context == ItemDisplayContext.FIXED || context == ItemDisplayContext.HEAD) return 1;
        if (!context.firstPerson()) {
            if (context == ItemDisplayContext.GROUND) {
                if (!view.sizesDropped) return 1;
            } else if (!view.sizesThirdPerson || holder == null
                    || !view.sizesWho.allows(holder == Minecraft.getInstance().player)) {
                return 1;
            }
        }
        Float scale = org.pioneers.utility.core.ItemGroups.size(view.sizes, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        return scale == null ? 1f : scale;
    }
}
