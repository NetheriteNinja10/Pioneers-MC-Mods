package org.pioneers.renderer.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import org.pioneers.renderer.color.AutoColor;

/** Fluid sprite and tint from NeoForge's client fluid extensions, so modded fluids are coloured right. */
final class NeoForgeFluids implements AutoColor.Fluids {
    @Override
    public TextureAtlasSprite sprite(FluidState fluid) {
        var texture = IClientFluidTypeExtensions.of(fluid).getStillTexture(fluid, null, null);
        return texture == null ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
    }

    @Override
    public int tint(FluidState fluid) {
        return IClientFluidTypeExtensions.of(fluid).getTintColor();
    }
}
