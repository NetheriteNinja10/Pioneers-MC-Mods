package org.pioneers.utility.mc.mixin;

import net.minecraft.client.renderer.CubeMap;
import org.pioneers.utility.core.Panorama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The menu's cube: its two angles are the tilt and the turn. */
@Mixin(CubeMap.class)
public class CubeMapMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float pioneers$tilt(float value) {
        return Panorama.tilt(value);
    }

    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float pioneers$turn(float value) {
        return Panorama.turn(value);
    }
}
