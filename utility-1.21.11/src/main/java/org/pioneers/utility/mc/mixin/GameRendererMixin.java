package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.pioneers.utility.core.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    /** the large totem that spins across the screen when it saves you */
    @Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
    private void pioneers$totem(ItemStack stack, CallbackInfo ci) {
        if (!Config.data.view.totemAnimation && stack.is(Items.TOTEM_OF_UNDYING)) ci.cancel();
    }
}
