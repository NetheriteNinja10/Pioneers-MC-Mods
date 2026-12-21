package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.shaders.ShaderSource;
import com.mojang.blaze3d.shaders.ShaderType;
import net.minecraft.resources.Identifier;
import org.pioneers.renderer.compat.CoreShaders;
import org.pioneers.renderer.sky.EndPortalShader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Changes the game's own shaders as they are compiled. Their imports have been filled in by then. */
@Mixin(GlDevice.class)
public abstract class GlDeviceMixin {
    @Redirect(method = "compileShader", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/shaders/ShaderSource;get(Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/shaders/ShaderType;)Ljava/lang/String;"))
    private String pioneers$patch(ShaderSource sources, Identifier id, ShaderType type) {
        String source = sources.get(id, type);
        if (source == null || !id.getNamespace().equals("minecraft")) return source;
        String portal = EndPortalShader.source(id.getPath(), type == ShaderType.FRAGMENT);
        if (portal != null) return portal;
        return type == ShaderType.VERTEX ? CoreShaders.patch(id.getPath(), source) : CoreShaders.patchFragment(id.getPath(), source);
    }
}
