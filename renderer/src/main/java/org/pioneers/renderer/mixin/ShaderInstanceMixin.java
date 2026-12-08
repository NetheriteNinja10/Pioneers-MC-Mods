package org.pioneers.renderer.mixin;

import net.minecraft.client.renderer.ShaderInstance;
import org.pioneers.renderer.color.ColorLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceMixin {
    @Inject(method = "apply", at = @At("RETURN"))
    private void pioneers$apply(CallbackInfo ci) {
        if (org.pioneers.renderer.PioneersRenderer.GL_CHECK) {
            int error = org.lwjgl.opengl.GL20.glGetError();
            if (error != 0) org.pioneers.renderer.PioneersRenderer.LOGGER.warn("GL error 0x{} inside vanilla apply of {}", Integer.toHexString(error), ((ShaderInstance) (Object) this).getName());
        }
        ShaderInstance shader = (ShaderInstance) (Object) this;
        ColorLighting.apply(shader.getId());
        org.pioneers.renderer.sky.EndPortalShader.apply(shader.getName(), shader.getId());
    }

    @Inject(method = "apply", at = @At("HEAD"))
    private void pioneers$applyStart(CallbackInfo ci) {
        if (org.pioneers.renderer.PioneersRenderer.GL_CHECK) {
            ShaderInstance self = (ShaderInstance) (Object) this;
            int error = org.lwjgl.opengl.GL20.glGetError();
            if (error != 0) org.pioneers.renderer.PioneersRenderer.LOGGER.warn("GL error 0x{} entering apply of {}", Integer.toHexString(error), self.getName());
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void pioneers$close(CallbackInfo ci) {
        ColorLighting.forget(((ShaderInstance) (Object) this).getId());
        org.pioneers.renderer.sky.EndPortalShader.forget(((ShaderInstance) (Object) this).getId());
    }
}
