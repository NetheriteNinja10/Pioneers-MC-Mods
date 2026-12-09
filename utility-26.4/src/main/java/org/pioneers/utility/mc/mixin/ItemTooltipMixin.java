package org.pioneers.utility.mc.mixin;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.mc.ItemLooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
abstract class ItemTooltipMixin {
    @Inject(method = "getTooltipFromItem", at = @At("RETURN"), cancellable = true)
    private static void pioneers$lines(Minecraft minecraft, ItemStack item, CallbackInfoReturnable<List<Component>> cir) {
        cir.setReturnValue(ItemLooks.lines(item, cir.getReturnValue()));
    }
}
