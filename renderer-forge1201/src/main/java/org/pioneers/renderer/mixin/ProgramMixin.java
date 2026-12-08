package org.pioneers.renderer.mixin;

import com.mojang.blaze3d.shaders.Program;
import java.io.InputStream;
import java.nio.charset.Charset;
import org.apache.commons.io.IOUtils;
import org.pioneers.renderer.compat.CoreShaders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Minecraft 1.20.1 version of the shared ProgramMixin: Forge 1.20.1 does not provide MixinExtras, so the shader source
 * is patched with a plain redirect and the shader's type and name are remembered by a head injection.
 */
@Mixin(Program.class)
public abstract class ProgramMixin {
    private static Program.Type pioneers$type;
    private static String pioneers$name;

    @Inject(method = "compileShaderInternal", at = @At("HEAD"))
    private static void pioneers$remember(Program.Type type, String name, InputStream in, String directory,
            com.mojang.blaze3d.preprocessor.GlslPreprocessor preprocessor, CallbackInfoReturnable<Integer> cir) {
        pioneers$type = type;
        pioneers$name = name;
    }

    @Redirect(method = "compileShaderInternal", at = @At(value = "INVOKE",
            target = "Lorg/apache/commons/io/IOUtils;toString(Ljava/io/InputStream;Ljava/nio/charset/Charset;)Ljava/lang/String;", remap = false))
    private static String pioneers$patch(InputStream in, Charset charset) throws java.io.IOException {
        String source = IOUtils.toString(in, charset);
        if (source == null) return null;
        String portal = org.pioneers.renderer.sky.EndPortalShader.source(pioneers$name, pioneers$type == Program.Type.FRAGMENT);
        if (portal != null) return portal;
        return pioneers$type == Program.Type.VERTEX ? CoreShaders.patch(pioneers$name, source) : source;
    }
}
