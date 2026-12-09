package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Glints;
import org.pioneers.utility.core.Sync;
import org.pioneers.utility.mc.mixin.BufferSourceAccessor;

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

        ResourceLocation texture(boolean entity) {
            return ResourceLocation.fromNamespaceAndPath(Utility.ID, "glint/" + number + (entity ? "_entity" : "_item"));
        }
    }

    /** yourself and as many others as can be told apart at once */
    private static final int MOST = 33;
    private static final List<Owner> STACK = new ArrayList<>();
    private static final Map<String, Painted> PAINTED = new HashMap<>();

    private GlintLooks() {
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

    /** the render type to use in place of one of the game's glint types */
    public static RenderType swap(RenderType type, boolean armour, boolean entityPattern) {
        Owner owner = STACK.isEmpty() ? null : STACK.get(STACK.size() - 1);
        if (owner == null) return type;
        Glints.Look look = armour ? owner.armour() : owner.items();
        if (look == null) return type;
        Painted painted = painted(owner.key(), look);
        if (painted == null) return type;
        RenderType own = painted.types.get(type);
        if (own == null) {
            own = copy(type, painted.texture(entityPattern), painted.number);
            painted.types.put(type, own);
            // the game draws glint after what it covers, which needs a buffer of its own
            ((BufferSourceAccessor) Minecraft.getInstance().renderBuffers().bufferSource()).pioneers$fixed()
                    .put(own, new ByteBufferBuilder(own.bufferSize()));
        }
        return own;
    }

    private static RenderType copy(RenderType base, ResourceLocation texture, int number) {
        return new RenderType("pioneers_glint_" + number, base.format(), base.mode(), base.bufferSize(), false, false,
                () -> {
                    base.setupRenderState();
                    Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(true, false);
                    RenderSystem.setShaderTexture(0, texture);
                }, base::clearRenderState) {
        };
    }

    private static Painted painted(String key, Glints.Look look) {
        long now = Util.getMillis();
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
            paint(ItemRenderer.ENCHANTED_GLINT_ENTITY, painted.texture(true), look);
        }
        return painted;
    }

    /** registers the game's (or the resource pack's) glint picture again, in the look's colours */
    private static void paint(ResourceLocation from, ResourceLocation to, Glints.Look look) {
        Minecraft mc = Minecraft.getInstance();
        try (InputStream in = mc.getResourceManager().open(from); NativeImage source = NativeImage.read(in)) {
            int width = source.getWidth(), height = source.getHeight();
            int[] argb = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) argb[y * width + x] = swapRedBlue(source.getPixelRGBA(x, y));
            }
            int[] painted = Glints.paint(argb, width, height, look);
            NativeImage image = new NativeImage(width, height, false);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) image.setPixelRGBA(x, y, swapRedBlue(painted[y * width + x]));
            }
            mc.getTextureManager().register(to, new DynamicTexture(image));
        } catch (IOException e) {
            Utility.LOGGER.warn("cannot recolour {}", from, e);
        }
    }

    private static int swapRedBlue(int colour) {
        return colour & 0xFF00FF00 | (colour & 0xFF) << 16 | colour >> 16 & 0xFF;
    }
}
