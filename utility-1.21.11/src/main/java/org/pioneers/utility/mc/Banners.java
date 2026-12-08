package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Images;
import org.pioneers.utility.core.Sync;

/** The banner area of a shield: full-detail patterns (the banner fix) and the player's own image. */
public final class Banners {
    private static final List<String> FRAMES = new ArrayList<>();
    private static Images.Animation animation;

    private Banners() {
    }

    static List<String> frames() {
        return FRAMES;
    }

    static int[] size() {
        return animation == null ? new int[] {0, 0} : new int[] {animation.width(), animation.height()};
    }

    static void reload() {
        Minecraft mc = Minecraft.getInstance();
        for (String id : FRAMES) mc.getTextureManager().release(Identifier.parse(id));
        FRAMES.clear();
        animation = null;
        String name = Config.data.banner.file;
        if (name.isEmpty()) return;
        Path folder = Config.dir.resolve("banners");
        Path file = folder.resolve(name).normalize();
        if (!file.startsWith(folder) || !Files.isRegularFile(file)) return;
        try {
            animation = Images.load(file);
        } catch (IOException | RuntimeException e) {
            Utility.LOGGER.warn("cannot load shield image {}", file, e);
            return;
        }
        int index = 0;
        for (Images.Frame frame : animation.frames()) {
            NativeImage image = new NativeImage(animation.width(), animation.height(), false);
            for (int y = 0; y < animation.height(); y++) {
                for (int x = 0; x < animation.width(); x++) {
                    image.setPixel(x, y, frame.argb()[y * animation.width() + x]);
                }
            }
            Identifier id = Identifier.fromNamespaceAndPath(Utility.ID, "banner/" + index++);
            mc.getTextureManager().register(id, new DynamicTexture(id::toString, image));
            FRAMES.add(id.toString());
        }
    }

    /** called after vanilla submitted a shield item; the pose is the item model space */
    public static void renderShield(DataComponentMap components, PoseStack pose, SubmitNodeCollector collector,
            int light, int overlay) {
        BannerPatternLayers layers = components == null ? BannerPatternLayers.EMPTY
                : components.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
        DyeColor base = components == null ? null : components.get(DataComponents.BASE_COLOR);
        boolean patterned = !layers.layers().isEmpty() || base != null;
        boolean self = Holder.entity == null || Holder.entity == Minecraft.getInstance().player;
        Config.Banner custom = Config.data.banner;
        // another player's own shared image comes before what we would draw on their shield
        String theirs = !self && Holder.entity instanceof net.minecraft.world.entity.player.Player player
                ? Sync.shield(player.getUUID().toString()) : null;
        boolean image = custom.enabled && !FRAMES.isEmpty() && custom.who.allows(self);
        boolean fix = Config.data.fixes.shieldBanner && patterned;
        if (theirs == null && !image && !fix) return;
        pose.pushPose();
        pose.scale(1, -1, -1);
        if (theirs != null) {
            collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Identifier.parse(theirs)),
                    (at, out) -> quad(at, out, -2.02f, 0, 0, 1, 1, -1, light, overlay));
        } else if (image) {
            int frame = custom.animate ? animation.frameAt(System.currentTimeMillis()) : 0;
            float x = custom.x, y = custom.y, x2 = custom.x + custom.w, y2 = custom.y + custom.h;
            collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Identifier.parse(FRAMES.get(frame))),
                    (at, out) -> quad(at, out, -2.02f, x, y, x2, y2, -1, light, overlay));
        } else {
            // the banner's own 20x40 pattern textures instead of the 10x20 shield ones
            layer(pose, collector.order(1), Sheets.BANNER_BASE, false, -2.02f,
                    (base == null ? DyeColor.WHITE : base).getTextureDiffuseColor(), light, overlay);
            float z = -2.03f;
            int count = 0;
            for (BannerPatternLayers.Layer l : layers.layers()) {
                if (count++ == 16) break;
                layer(pose, collector.order(1 + count), Sheets.getBannerMaterial(l.pattern()), true, z,
                        l.color().getTextureDiffuseColor(), light, overlay);
                z -= 0.006f;
            }
        }
        pose.popPose();
    }

    private static void layer(PoseStack pose, OrderedSubmitNodeCollector collector, Material material, boolean blended,
            float z, int colour, int light, int overlay) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getAtlasManager().get(material);
        RenderType type = blended ? RenderTypes.entityNoOutline(material.atlasLocation())
                : RenderTypes.entitySolid(material.atlasLocation());
        // front face of the banner flag inside its 64x64 texture
        float u0 = sprite.getU(1 / 64f), v0 = sprite.getV(1 / 64f), u1 = sprite.getU(21 / 64f), v1 = sprite.getV(41 / 64f);
        collector.submitCustomGeometry(pose, type,
                (at, out) -> quad(at, out, z, u0, v0, u1, v1, colour | 0xFF000000, light, overlay));
    }

    /** the 10x20 pixel area in the middle of the shield plate, at depth z (pixels); both windings (the one facing away sits a hair behind) */
    private static void quad(PoseStack.Pose pose, VertexConsumer out, float z, float u0, float v0, float u1, float v1,
            int colour, int light, int overlay) {
        float[][] corners = {{-5, -10, u1, v0}, {-5, 10, u1, v1}, {5, 10, u0, v1}, {5, -10, u0, v0}};
        for (int winding = 0; winding < 2; winding++) {
            for (int i = 0; i < 4; i++) {
                float[] c = corners[winding == 0 ? i : 3 - i];
                out.addVertex(pose, c[0] / 16, c[1] / 16, (z + winding * 0.002f) / 16).setColor(colour).setUv(c[2], c[3])
                        .setOverlay(overlay).setLight(light).setNormal(pose, 0, 0, -1);
            }
        }
    }
}
