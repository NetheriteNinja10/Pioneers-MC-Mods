package org.pioneers.utility.mc.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;
import org.pioneers.utility.mc.Optimizers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
abstract class CrossbowItemMixin {
    @Inject(method = "use", at = @At("RETURN"))
    private void pioneers$predictShot(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!level.isClientSide || !(player instanceof LocalPlayer)) return;
        ItemStack stack = player.getItemInHand(hand);
        ChargedProjectiles load = stack.get(DataComponents.CHARGED_PROJECTILES);
        // on the client a charged crossbow stays charged after use(); only the server empties it
        if (load != null && !load.isEmpty()) Optimizers.firedCrossbow(stack, load);
    }
}
