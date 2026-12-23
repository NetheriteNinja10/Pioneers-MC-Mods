package org.pioneers.beta.mixin;

import net.minecraft.client.render.WorldRenderer;
import org.lwjgl.opengl.GL11;
import org.pioneers.beta.render.RenderConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A sun and moon drawn several times larger: the view is widened round them and put back before the stars. */
@Mixin(WorldRenderer.class)
public class BigSunMixin {
    private boolean pioneers$widened;

    @Inject(method = "renderSky", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/texture/TextureManager;getTextureId(Ljava/lang/String;)I"))
    private void pioneers$widen(float tickDelta, CallbackInfo info) {
        pioneers$widened = RenderConfig.settings.enabled && RenderConfig.settings.bigSun;
        if (!pioneers$widened) return;
        GL11.glPushMatrix();
        GL11.glScalef(2.6f, 1, 2.6f);
    }

    @Inject(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;calculateSkyLightIntensity(F)F"))
    private void pioneers$narrow(float tickDelta, CallbackInfo info) {
        if (pioneers$widened) GL11.glPopMatrix();
        pioneers$widened = false;
    }
}
