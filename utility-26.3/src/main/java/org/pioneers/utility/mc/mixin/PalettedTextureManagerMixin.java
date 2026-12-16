package org.pioneers.utility.mc.mixin;

import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.resources.Identifier;
import org.pioneers.utility.mc.TrimTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes which picture and palette each prepared trim stands for, so ours can be made from the same two. */
@Mixin(PalettedTextureManager.class)
abstract class PalettedTextureManagerMixin {
    @Inject(method = "getOrPrepare", at = @At("RETURN"))
    private void pioneers$note(Identifier base, Identifier palette, CallbackInfoReturnable<PalettedTextureManager.Handle> info) {
        TrimTextures.GAME.put(info.getReturnValue(), new TrimTextures.Picture(base, palette));
    }
}
