package org.pioneers.renderer.color;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Guesses a light colour from a texture: the bright, saturated pixels are taken to be the glowing part.
 * Client thread only. Returns null when there is nothing to read.
 */
public final class AutoColor {
    private AutoColor() {
    }

    /** Where a fluid's sprite and tint come from; each loader supplies its own. */
    public interface Fluids {
        TextureAtlasSprite sprite(FluidState fluid);

        int tint(FluidState fluid);
    }

    /** Vanilla fallback: the fluid block's particle sprite, water tinted blue. */
    public static Fluids fluids = new Fluids() {
        @Override
        public TextureAtlasSprite sprite(FluidState fluid) {
            return Minecraft.getInstance().getBlockRenderer().getBlockModel(fluid.createLegacyBlock()).particleIcon();
        }

        @Override
        public int tint(FluidState fluid) {
            return fluid.is(net.minecraft.tags.FluidTags.WATER) ? 0x3F76E4 : 0xFFFFFF;
        }
    };

    private static final class Tally {
        double red, green, blue, weight;

        void add(NativeImage image) {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int abgr = net.minecraft.util.ARGB.toABGR(image.getPixel(x, y));
                    if ((abgr >>> 24) < 128) continue;
                    int r = abgr & 0xFF, g = abgr >> 8 & 0xFF, b = abgr >> 16 & 0xFF;
                    int max = Math.max(r, Math.max(g, b));
                    if (max == 0) continue;
                    int min = Math.min(r, Math.min(g, b));
                    double value = max / 255.0;
                    double saturation = (max - min) / (double) max;
                    double w = value * value * value * (0.03 + saturation * saturation);
                    red += r * w;
                    green += g * w;
                    blue += b * w;
                    weight += w;
                }
            }
        }

        Integer color() {
            if (weight <= 0) return null;
            double r = red / weight, g = green / weight, b = blue / weight;
            double max = Math.max(r, Math.max(g, b));
            if (max <= 0) return null;
            // light is brighter and a little purer than the paint that stands for it
            double[] c = {r / max, g / max, b / max};
            int packed = 0;
            for (double channel : c) {
                double boosted = org.pioneers.renderer.Util.clamp(1.0 - (1.0 - channel) * 1.3, 0.0, 1.0);
                packed = packed << 8 | (int) Math.round(boosted * 255);
            }
            return packed;
        }
    }

    public static Integer block(Block block) {
        Tally tally = new Tally();
        try {
            BlockState state = brightest(block);
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty() && state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) {
                TextureAtlasSprite sprite = fluids.sprite(fluid);
                if (sprite != null) {
                    int tint = fluids.tint(fluid);
                    tally.add(((org.pioneers.renderer.mixin.SpriteContentsAccessor) sprite.contents()).pioneers$originalImage());
                    Integer color = tally.color();
                    return color == null ? null : multiply(color, tint);
                }
            }
            for (TextureAtlasSprite sprite : sprites(Minecraft.getInstance().getBlockRenderer().getBlockModel(state))) tally.add(((org.pioneers.renderer.mixin.SpriteContentsAccessor) sprite.contents()).pioneers$originalImage());
        } catch (RuntimeException e) {
            return null;
        }
        return tally.color();
    }

    public static Integer item(Item item) {
        Tally tally = new Tally();
        try {
            for (TextureAtlasSprite sprite : sprites(new ItemStack(item))) tally.add(((org.pioneers.renderer.mixin.SpriteContentsAccessor) sprite.contents()).pioneers$originalImage());
        } catch (RuntimeException e) {
            return null;
        }
        return tally.color();
    }

    @SuppressWarnings("unchecked")
    public static Integer entity(EntityType<?> type) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return null;
        try {
            Entity entity = type.create(minecraft.level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
            if (entity == null) return null;
            EntityRenderer<? super Entity, ?> renderer =
                    (EntityRenderer<? super Entity, ?>) minecraft.getEntityRenderDispatcher().getRenderer(entity);
            if (!(renderer instanceof LivingEntityRenderer<?, ?, ?> living)) return null;
            Identifier texture = texture(living, entity);
            if (texture == null || texture.equals(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)) return null;
            try (InputStream in = minecraft.getResourceManager().open(texture);
                    NativeImage image = NativeImage.read(in)) {
                Tally tally = new Tally();
                tally.add(image);
                return tally.color();
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** A lit furnace rather than a cold one. */
    private static BlockState brightest(Block block) {
        BlockState best = block.defaultBlockState();
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            if (LightProps.emission(state) > LightProps.emission(best)) best = state;
        }
        return best;
    }

    private static Set<TextureAtlasSprite> sprites(BlockStateModel model) {
        Set<TextureAtlasSprite> sprites = new LinkedHashSet<>();
        for (BlockModelPart part : model.collectParts(RandomSource.create(42))) {
            for (Direction side : new Direction[] {null, Direction.DOWN, Direction.UP, Direction.NORTH,
                    Direction.SOUTH, Direction.WEST, Direction.EAST}) {
                part.getQuads(side).forEach(quad -> sprites.add(quad.sprite()));
            }
        }
        if (sprites.isEmpty()) sprites.add(model.particleIcon());
        return sprites;
    }

    /** A block's item takes the block's textures; anything else the sprite its model breaks into. */
    private static Set<TextureAtlasSprite> sprites(ItemStack stack) {
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem item) {
            return sprites(Minecraft.getInstance().getBlockRenderer().getBlockModel(item.getBlock().defaultBlockState()));
        }
        net.minecraft.client.renderer.item.ItemStackRenderState state = new net.minecraft.client.renderer.item.ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack,
                net.minecraft.world.item.ItemDisplayContext.GUI, Minecraft.getInstance().level, null, 0);
        Set<TextureAtlasSprite> sprites = new LinkedHashSet<>();
        TextureAtlasSprite sprite = state.pickParticleIcon(RandomSource.create(42));
        if (sprite != null) sprites.add(sprite);
        return sprites;
    }

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.world.entity.LivingEntity, S extends net.minecraft.client.renderer.entity.state.LivingEntityRenderState>
            Identifier texture(LivingEntityRenderer<?, ?, ?> renderer, Entity entity) {
        LivingEntityRenderer<T, S, ?> typed = (LivingEntityRenderer<T, S, ?>) renderer;
        S state = typed.createRenderState((T) entity, 1);
        return typed.getTextureLocation(state);
    }

    private static int multiply(int color, int tint) {
        int r = (color >> 16 & 0xFF) * (tint >> 16 & 0xFF) / 255;
        int g = (color >> 8 & 0xFF) * (tint >> 8 & 0xFF) / 255;
        int b = (color & 0xFF) * (tint & 0xFF) / 255;
        return r << 16 | g << 8 | b;
    }
}
