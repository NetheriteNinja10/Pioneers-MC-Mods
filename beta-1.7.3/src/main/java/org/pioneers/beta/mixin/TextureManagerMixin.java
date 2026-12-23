package org.pioneers.beta.mixin;

import net.minecraft.client.texture.ImageDownload;
import net.minecraft.client.texture.ImageProcessor;
import net.minecraft.client.texture.TextureManager;
import org.pioneers.beta.skin.Skins;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skins and capes come from the player's Minecraft profile instead of the old web addresses. */
@Mixin(TextureManager.class)
public class TextureManagerMixin {
    @Inject(method = "downloadTexture", at = @At("HEAD"), cancellable = true)
    private void pioneers$skin(String url, String backup, CallbackInfoReturnable<Integer> result) {
        if (url == null || !url.endsWith(".png")) return;
        if (url.startsWith(Skins.SKIN_PREFIX)) {
            result.setReturnValue(Skins.skinTexture(url.substring(Skins.SKIN_PREFIX.length(), url.length() - 4)));
        } else if (url.startsWith(Skins.CAPE_PREFIX)) {
            result.setReturnValue(Skins.capeTexture(url.substring(Skins.CAPE_PREFIX.length(), url.length() - 4)));
        }
    }

    @Inject(method = "downloadImage", at = @At("HEAD"), cancellable = true)
    private void pioneers$noOldDownload(String url, ImageProcessor processor, CallbackInfoReturnable<ImageDownload> result) {
        if (url != null && (url.startsWith(Skins.SKIN_PREFIX) || url.startsWith(Skins.CAPE_PREFIX))) result.setReturnValue(null);
    }

    @Inject(method = "reload", at = @At("TAIL"))
    private void pioneers$reload(CallbackInfo info) {
        Skins.reload();
    }
}
