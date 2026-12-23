package org.pioneers.beta.mixin;

import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.pioneers.beta.render.Renderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Entities take the light of where they stand. */
@Mixin(EntityRenderDispatcher.class)
public class EntityLightMixin {
    private static final float[] PIONEERS$PLAIN = {1, 1, 1};

    @Inject(method = "render(Lnet/minecraft/entity/Entity;F)V", at = @At("HEAD"))
    private void pioneers$light(Entity entity, float tickDelta, CallbackInfo info) {
        if (Renderer.on()) Renderer.lights(Renderer.tint(entity.x, entity.y - entity.standingEyeHeight + entity.height * 0.6, entity.z));
    }

    @Inject(method = "render(Lnet/minecraft/entity/Entity;F)V", at = @At("RETURN"))
    private void pioneers$plain(Entity entity, float tickDelta, CallbackInfo info) {
        if (Renderer.on()) Renderer.lights(PIONEERS$PLAIN);
    }
}
