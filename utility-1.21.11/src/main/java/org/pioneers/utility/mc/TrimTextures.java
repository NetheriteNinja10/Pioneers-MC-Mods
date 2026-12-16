package org.pioneers.utility.mc;

import net.minecraft.client.renderer.rendertype.LayeringTransform;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Trim pictures in colours of our own. A pattern is drawn in the 8 greys of the trim palette; each grey is swapped for
 * the colour of that shade, and the result kept as a texture of its own.
 */
public final class TrimTextures {
    /** every shade white, to be coloured while drawing */
    public static final int[] WHITE = {0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF};
    private static final int MOST = 256;

    private static final Map<String, Identifier> TEXTURES = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<Identifier, RenderType> SOLID = new HashMap<>(), GLOW = new HashMap<>();
    /** which picture each of our solid types draws, for a mod that wants to draw it again (the Pioneers renderer) */
    private static final Map<RenderType, Identifier> PICTURES = new HashMap<>();
    private static RenderPipeline pipeline;
    private static int next;

    private TrimTextures() {
    }

    /**
     * The picture of a trim sprite such as "trims/entity/humanoid/coast_gold" in the given shades (RRGGBB, lightest
     * first), or in its own material's colours when they are null. Null when it cannot be made.
     */
    public static Identifier get(Identifier sprite, int[] shades) {
        String key = sprite + (shades == null ? "" : Arrays.toString(shades));
        Identifier made = TEXTURES.get(key);
        if (made != null || TEXTURES.containsKey(key)) return made;
        made = make(sprite, shades);
        TEXTURES.put(key, made);
        Iterator<Identifier> oldest = TEXTURES.values().iterator();
        while (TEXTURES.size() > MOST && oldest.hasNext()) {
            Identifier old = oldest.next();
            oldest.remove();
            if (old != null) {
                GLOW.remove(old);
                RenderType solid = SOLID.remove(old);
                if (solid != null) PICTURES.remove(solid);
                Minecraft.getInstance().getTextureManager().release(old);
            }
        }
        return made;
    }

    public static RenderType solid(Identifier texture) {
        return SOLID.computeIfAbsent(texture, t -> {
            RenderType type = RenderTypes.armorCutoutNoCull(t);
            PICTURES.put(type, t);
            FabricLoader.getInstance().getObjectShare().put("pioneers_utility:trim_textures", PICTURES);
            return type;
        });
    }

    /** the picture added onto what is there, unlit, as strongly as each pixel is opaque */
    public static RenderType glow(Identifier texture) {
        if (pipeline == null) {
            pipeline = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("pioneers_utility", "pipeline/trim_aura"))
                    .withBlend(BlendFunction.LIGHTNING)
                    .withCull(false)
                    // the menu pipelines this starts from skip the depth test: without one it shows through walls
                    .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                    .withDepthWrite(false)
                    .build();
        }
        return GLOW.computeIfAbsent(texture, t -> RenderType.create("pioneers_trim_aura",
                RenderSetup.builder(pipeline).withTexture("Sampler0", t).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).sortOnUpload().createRenderSetup()));
    }

    private static Identifier make(Identifier sprite, int[] shades) {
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
                    int pixel = grey.getPixel(x, y);
                    if ((pixel >>> 24) != 0) {
                        for (int i = 0; i < Math.min(8, keys.getWidth()); i++) {
                            if ((keys.getPixel(i, 0) & 0xFFFFFF) != (pixel & 0xFFFFFF)) continue;
                            pixel = pixel & 0xFF000000 | (shades == null ? own.getPixel(i, 0) : shades[i]) & 0xFFFFFF;
                            break;
                        }
                    }
                    out.setPixel(x, y, pixel);
                }
            }
            Identifier id = Identifier.fromNamespaceAndPath("pioneers_utility", "trim/" + next++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, out));
            return id;
        } catch (Exception e) {
            Utility.LOGGER.warn("could not make the trim picture {}", sprite, e);
            return null;
        }
    }

    private static Identifier palette(String name) {
        return Identifier.withDefaultNamespace("textures/trims/color_palettes/" + name + ".png");
    }

    private static NativeImage read(Identifier file) throws Exception {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file)) {
            return NativeImage.read(in);
        }
    }
}
