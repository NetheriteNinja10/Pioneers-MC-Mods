package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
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

    /** a trim as the game asks for it: the pattern's grey picture and the material's palette */
    public record Picture(Identifier base, Identifier palette) {
    }

    /** filled in as the game prepares each trim */
    public static final Map<Object, Picture> GAME = new WeakHashMap<>();

    /**
     * The picture of a trim in the given shades (RRGGBB, lightest
     * first), or in its own material's colours when they are null. Null when it cannot be made.
     */
    public static Identifier get(Picture picture, int[] shades) {
        String key = picture.toString() + (shades == null ? "" : Arrays.toString(shades));
        Identifier made = TEXTURES.get(key);
        if (made != null || TEXTURES.containsKey(key)) return made;
        made = make(picture, shades);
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
            pipeline = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexShader("core/position_tex_color")
                    .withFragmentShader("core/position_tex_color")
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withLocation(Identifier.fromNamespaceAndPath("pioneers_utility", "pipeline/trim_aura"))
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withCull(false)
                    .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
                    .build();
        }
        return GLOW.computeIfAbsent(texture, t -> RenderType.create("pioneers_trim_aura",
                RenderSetup.builder(stage -> pipeline).withTexture("Sampler0", t).sortOnUpload().createRenderSetup()));
    }

    private static Identifier make(Picture picture, int[] shades) {
        try (NativeImage grey = read(texture(picture.base()));
                NativeImage keys = read(texture(Identifier.withDefaultNamespace("palettes/trim_base")));
                NativeImage own = shades == null ? read(texture(picture.palette().withPrefix("palettes/"))) : null) {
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
            Minecraft.getInstance().getTextureManager()
                    .registerProvider(id, new ExternalTextureProvider(TextureResources.from2dImage(id::toString, out)));
            return id;
        } catch (Exception e) {
            Utility.LOGGER.warn("could not make the trim picture {}", picture, e);
            return null;
        }
    }

    private static Identifier texture(Identifier id) {
        return id.withPath(path -> "textures/" + path + ".png");
    }

    private static NativeImage read(Identifier file) throws Exception {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file)) {
            return NativeImage.read(in);
        }
    }
}
