package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Trim pictures in colours of our own. A pattern is drawn in the 8 greys of the trim palette; each grey is swapped for
 * the colour of that shade, and the result kept as a texture of its own.
 */
public final class TrimTextures {
    /** every shade white, to be coloured while drawing */
    public static final int[] WHITE = {0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF};
    private static final int MOST = 256;

    private static final Map<String, ResourceLocation> TEXTURES = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<ResourceLocation, RenderType> GLOW = new HashMap<>();
    private static int next;

    private TrimTextures() {
    }

    /**
     * The picture of a trim sprite such as "trims/models/armor/coast_leggings_gold" in the given shades (RRGGBB,
     * lightest first), or in its own material's colours when they are null. Null when it cannot be made.
     */
    public static ResourceLocation get(ResourceLocation sprite, int[] shades) {
        String key = sprite + (shades == null ? "" : Arrays.toString(shades));
        ResourceLocation made = TEXTURES.get(key);
        if (made != null || TEXTURES.containsKey(key)) return made;
        made = make(sprite, shades);
        TEXTURES.put(key, made);
        Iterator<ResourceLocation> oldest = TEXTURES.values().iterator();
        while (TEXTURES.size() > MOST && oldest.hasNext()) {
            ResourceLocation old = oldest.next();
            oldest.remove();
            if (old != null) {
                GLOW.remove(old);
                Minecraft.getInstance().getTextureManager().release(old);
            }
        }
        return made;
    }

    /** the picture added onto what is there, as strongly as each pixel is opaque */
    public static RenderType glow(ResourceLocation texture) {
        return GLOW.computeIfAbsent(texture, t -> {
            RenderType base = RenderType.armorCutoutNoCull(t);
            return new RenderType("pioneers_trim_aura", base.format(), base.mode(), base.bufferSize(), false, false, () -> {
                base.setupRenderState();
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.depthMask(false);
            }, () -> {
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
                base.clearRenderState();
            }) {
            };
        });
    }

    private static ResourceLocation make(ResourceLocation sprite, int[] shades) {
        String path = sprite.getPath();
        boolean darker = path.endsWith("_darker");
        String plain = darker ? path.substring(0, path.length() - "_darker".length()) : path;
        int cut = plain.lastIndexOf('_');
        if (cut < 0) return null;
        String material = plain.substring(cut + 1) + (darker ? "_darker" : "");
        try (NativeImage grey = read(sprite.withPath("textures/" + plain.substring(0, cut) + ".png"));
                NativeImage keys = read(palette("trim_palette"));
                NativeImage own = shades == null ? read(palette(material)) : null) {
            NativeImage out = new NativeImage(grey.getWidth(), grey.getHeight(), true);
            for (int y = 0; y < grey.getHeight(); y++) {
                for (int x = 0; x < grey.getWidth(); x++) {
                    // pixels are ABGR here
                    int pixel = grey.getPixelRGBA(x, y);
                    if ((pixel >>> 24) != 0) {
                        for (int i = 0; i < Math.min(8, keys.getWidth()); i++) {
                            if ((keys.getPixelRGBA(i, 0) & 0xFFFFFF) != (pixel & 0xFFFFFF)) continue;
                            int colour = shades == null ? own.getPixelRGBA(i, 0) & 0xFFFFFF
                                    : (shades[i] & 0xFF) << 16 | shades[i] & 0xFF00 | shades[i] >> 16 & 0xFF;
                            pixel = pixel & 0xFF000000 | colour;
                            break;
                        }
                    }
                    out.setPixelRGBA(x, y, pixel);
                }
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("pioneers_utility", "trim/" + next++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(out));
            return id;
        } catch (Exception e) {
            Utility.LOGGER.warn("could not make the trim picture {}", sprite, e);
            return null;
        }
    }

    private static ResourceLocation palette(String name) {
        return ResourceLocation.withDefaultNamespace("textures/trims/color_palettes/" + name + ".png");
    }

    private static NativeImage read(ResourceLocation file) throws Exception {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file)) {
            return NativeImage.read(in);
        }
    }
}
