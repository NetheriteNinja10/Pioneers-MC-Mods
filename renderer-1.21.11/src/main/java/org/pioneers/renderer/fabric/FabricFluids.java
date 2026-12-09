package org.pioneers.renderer.fabric;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.level.material.FluidState;
import org.pioneers.renderer.color.AutoColor;

/** Fluid sprite and tint from Fabric's render handler registry, so modded fluids are coloured right. */
final class FabricFluids implements AutoColor.Fluids {
    @Override
    public TextureAtlasSprite sprite(FluidState fluid) {
        FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getType());
        TextureAtlasSprite[] sprites = handler == null ? null : handler.getFluidSprites(null, null, fluid);
        return sprites != null && sprites.length > 0 ? sprites[0] : null;
    }

    @Override
    public int tint(FluidState fluid) {
        FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getType());
        return handler == null ? 0xFFFFFF : handler.getFluidColor(null, null, fluid);
    }
}
