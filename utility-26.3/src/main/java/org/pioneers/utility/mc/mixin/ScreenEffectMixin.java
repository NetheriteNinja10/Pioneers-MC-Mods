package org.pioneers.utility.mc.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.pioneers.utility.core.Config;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
abstract class ScreenEffectMixin {
    @Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
    private static void pioneers$lower(PoseStack pose, SubmitNodeCollector buffers, TextureAtlasSprite sprite,
            CallbackInfo ci) {
        if (Config.data.view.hideFire) {
            ci.cancel();
            return;
        }
        pose.pushPose();
        pose.translate(0, Config.data.view.fireHeight, 0);
    }

    @Inject(method = "submitFire", at = @At("RETURN"))
    private static void pioneers$restore(PoseStack pose, SubmitNodeCollector buffers, TextureAtlasSprite sprite,
            CallbackInfo ci) {
        pose.popPose();
    }
}
