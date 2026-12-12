package org.pioneers.utility.mc.mixin;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Drawing a texture that has no name, with a chosen pipeline. */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiBlitAccessor {
    @Invoker("innerBlit")
    void pioneers$blit(GuiPipeline pipeline, GpuTextureView view, GpuSampler sampler, int x0, int y0, int x1, int y1,
            float u0, float u1, float v0, float v1, int argb);
}
