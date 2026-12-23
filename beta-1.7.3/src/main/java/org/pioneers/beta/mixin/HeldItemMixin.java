package org.pioneers.beta.mixin;

import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;
import org.pioneers.beta.client.Ids;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.ItemGroups;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item sizes in the hand, and the height of the fire overlay. */
@Mixin(HeldItemRenderer.class)
public class HeldItemMixin {
    @Inject(method = "renderItem", at = @At("HEAD"))
    private void pioneers$size(LivingEntity entity, ItemStack stack, CallbackInfo info) {
        GL11.glPushMatrix();
        if (stack == null || !Config.data.view.itemSizes) return;
        Float size = ItemGroups.size(Config.data.view.sizes, Ids.of(stack.itemId));
        if (size != null) GL11.glScalef(size, size, size);
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void pioneers$sized(LivingEntity entity, ItemStack stack, CallbackInfo info) {
        GL11.glPopMatrix();
    }

    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
    private void pioneers$fire(float tickDelta, CallbackInfo info) {
        if (Config.data.view.hideFire) {
            info.cancel();
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(0, Config.data.view.fireHeight, 0);
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"))
    private void pioneers$fireDone(float tickDelta, CallbackInfo info) {
        if (!Config.data.view.hideFire) GL11.glPopMatrix();
    }
}
