package org.pioneers.utility.mc;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.pioneers.utility.core.Trims;

/** The custom trim colour of the armor piece being drawn: set when the piece starts, cleared when it is done. */
public final class TrimTint {
    /** ARGB, or 0 when the piece keeps its own trim colour */
    public static int colour;

    private TrimTint() {
    }

    public static void begin(LivingEntity entity, EquipmentSlot slot) {
        colour = 0;
        if (!(entity instanceof Player player)) return;
        ItemStack stack = entity.getItemBySlot(slot);
        if (stack.isEmpty()) return;
        String item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        colour = Trims.tint(player == Minecraft.getInstance().player ? null : player.getUUID().toString(), item,
                System.currentTimeMillis());
    }

    /** Trim pictures are made in each trim material's colours; the palest one takes a new colour best. */
    public static ResourceLocation palest(ResourceLocation sprite) {
        String path = sprite.getPath().replaceFirst("_(iron|netherite|redstone|copper|gold|emerald|diamond|lapis|amethyst|resin)(_darker)?$", "_quartz");
        return path.equals(sprite.getPath()) ? sprite : sprite.withPath(path);
    }

    /** Passes everything on with its colour multiplied by the trim colour. */
    public static VertexConsumer tinted(VertexConsumer to, int argb) {
        float r = (argb >> 16 & 255) / 255f, g = (argb >> 8 & 255) / 255f, b = (argb & 255) / 255f;
        return new VertexConsumer() {
            @Override
            public VertexConsumer addVertex(float x, float y, float z) {
                to.addVertex(x, y, z);
                return this;
            }

            @Override
            public VertexConsumer setColor(int red, int green, int blue, int alpha) {
                to.setColor(Math.round(red * r), Math.round(green * g), Math.round(blue * b), alpha);
                return this;
            }

            @Override
            public VertexConsumer setUv(float u, float v) {
                to.setUv(u, v);
                return this;
            }

            @Override
            public VertexConsumer setUv1(int u, int v) {
                to.setUv1(u, v);
                return this;
            }

            @Override
            public VertexConsumer setUv2(int u, int v) {
                to.setUv2(u, v);
                return this;
            }

            @Override
            public VertexConsumer setNormal(float x, float y, float z) {
                to.setNormal(x, y, z);
                return this;
            }
        };
    }
}
