package org.pioneers.utility.mc;

import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.pioneers.utility.mc.mixin.BufferSourceAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Glints;
import org.pioneers.utility.core.Sync;

/** Whose glint colour is in force while something is drawn, and the recoloured copies of the glint that draw it. */
public final class GlintLooks {
    /** the looks of whoever's things are being drawn: for items and for worn armour; null keeps the game's */
    public record Owner(String key, Glints.Look items, Glints.Look armour) {
    }

    /** one player's painted textures and the render types drawing with them */
    private static final class Painted {
        final int number;
        final Map<RenderType, RenderType> types = new IdentityHashMap<>();
        Glints.Look look;
        long used;

        Painted(int number) {
            this.number = number;
        }

        Identifier texture(boolean armour) {
            return Identifier.fromNamespaceAndPath(Utility.ID, "glint/" + number + (armour ? "_armour" : "_item"));
        }
    }

    /** yourself and as many others as can be told apart at once */
    private static final int MOST = 33;
    private static final List<Owner> STACK = new ArrayList<>();
    private static final Map<String, Painted> PAINTED = new HashMap<>();

    private GlintLooks() {
    }

    /** whose looks are in force now; null for the game's own */
    public static Owner current() {
        return STACK.isEmpty() ? null : STACK.get(STACK.size() - 1);
    }

    public static void begin(Owner owner) {
        STACK.add(owner);
    }

    public static void end() {
        if (!STACK.isEmpty()) STACK.remove(STACK.size() - 1);
    }

    public static Owner of(Entity entity) {
        if (!(entity instanceof Player player)) return null;
        if (player == Minecraft.getInstance().player) return self(Config.data.glint.held, Config.data.glint.armour);
        String id = player.getUUID().toString();
        Glints.Look look = Sync.glint(id);
        return look == null ? null : new Owner(id, look, look);
    }

    public static Owner inHand() {
        return self(Config.data.glint.held, false);
    }

    public static Owner inScreens() {
        return self(Config.data.glint.inventories, false);
    }

    private static Owner self(boolean items, boolean armour) {
        Glints.Look look = Glints.own();
        return look == null ? null : new Owner("self", items ? look : null, armour ? look : null);
    }

    /** the render type to use in place of one that draws the game's glint */
    public static RenderType swap(RenderType type, boolean armour) {
        Owner owner = current();
        if (owner == null) return type;
        Glints.Look look = armour ? owner.armour() : owner.items();
        if (look == null) return type;
        Painted painted = painted(owner.key(), look);
        if (painted == null) return type;
        RenderType own = painted.types.get(type);
        if (own == null) {
            own = copy(type, painted);
            painted.types.put(type, own);
            // the game draws glint after what it covers, which needs a buffer of its own
            ((BufferSourceAccessor) Minecraft.getInstance().renderBuffers().bufferSource()).pioneers$fixed()
                    .put(own, new ByteBufferBuilder(own.bufferSize()));
        }
        return own;
    }

    /** the same render type, sampling the painted glint where it sampled the game's */
    private static RenderType copy(RenderType base, Painted painted) {
        RenderSetup from = base.state;
        Map<String, RenderSetup.TextureBinding> textures = new HashMap<>(from.textures);
        textures.replaceAll((name, bound) -> {
            boolean item = bound.location().equals(ItemRenderer.ENCHANTED_GLINT_ITEM);
            if (!item && !bound.location().equals(ItemRenderer.ENCHANTED_GLINT_ARMOR)) return bound;
            return new RenderSetup.TextureBinding(painted.texture(!item), GlintLooks::smooth);
        });
        return RenderType.create("pioneers_glint_" + painted.number + "_" + painted.types.size(),
                new RenderSetup(from.pipeline, textures, from.useLightmap, from.useOverlay, from.layeringTransform, from.outputTarget, from.textureTransform, from.outlineProperty, from.affectsCrumbling, from.sortOnUpload, from.bufferSize));
    }

    private static GpuSampler smooth() {
        return RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
    }

    private static Painted painted(String key, Glints.Look look) {
        long now = System.currentTimeMillis();
        Painted painted = PAINTED.get(key);
        if (painted == null) {
            if (PAINTED.size() < MOST) {
                painted = new Painted(PAINTED.size());
            } else {
                // take over from whoever has not been seen for longest
                Map.Entry<String, Painted> oldest = PAINTED.entrySet().stream()
                        .min(Comparator.comparingLong(e -> e.getValue().used)).orElseThrow();
                if (now - oldest.getValue().used < 5000) return null;
                painted = PAINTED.remove(oldest.getKey());
                painted.look = null;
            }
            PAINTED.put(key, painted);
        }
        painted.used = now;
        if (!look.equals(painted.look)) {
            painted.look = look;
            paint(ItemRenderer.ENCHANTED_GLINT_ITEM, painted.texture(false), look);
            paint(ItemRenderer.ENCHANTED_GLINT_ARMOR, painted.texture(true), look);
        }
        return painted;
    }

    /** registers the game's (or the resource pack's) glint picture again, in the look's colours */
    private static void paint(Identifier from, Identifier to, Glints.Look look) {
        Minecraft mc = Minecraft.getInstance();
        try (InputStream in = mc.getResourceManager().open(from); NativeImage source = NativeImage.read(in)) {
            int width = source.getWidth(), height = source.getHeight();
            int[] argb = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) argb[y * width + x] = source.getPixel(x, y);
            }
            int[] painted = Glints.paint(argb, width, height, look);
            NativeImage image = new NativeImage(width, height, false);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) image.setPixel(x, y, painted[y * width + x]);
            }
            mc.getTextureManager().register(to, new DynamicTexture(to::toString, image));
        } catch (IOException e) {
            Utility.LOGGER.warn("cannot recolour {}", from, e);
        }
    }
}
