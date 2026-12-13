package org.pioneers.utility.mc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.pioneers.utility.core.Fx;

/** Draws the effect ribbons and ghosts into the world, depth-tested. */
final class WorldFx {
    private WorldFx() {
    }

    static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camera = context.camera().getPosition();
        PoseStack pose = context.matrixStack();
        Ghosts.render(mc, pose, buffers, camera);
        if (Fx.count() > 0 || org.pioneers.utility.core.HitRange.active()) {
            RenderType type = RenderType.debugQuads();
            VertexConsumer out = buffers.getBuffer(type);
            Fx.Sink sink = (x1, y1, z1, x2, y2, z2, width, argb) -> {
                Vec3 a = new Vec3(x1 - camera.x, y1 - camera.y, z1 - camera.z);
                Vec3 b = new Vec3(x2 - camera.x, y2 - camera.y, z2 - camera.z);
                // widen the ribbon sideways as seen from the camera
                Vec3 side = b.subtract(a).cross(a).normalize().scale(width / 2);
                vertex(out, pose, a.add(side), argb);
                vertex(out, pose, a.subtract(side), argb);
                vertex(out, pose, b.subtract(side), argb);
                vertex(out, pose, b.add(side), argb);
            };
            Fx.render(sink);
            if (mc.player != null && mc.getCameraEntity() == mc.player) {
                Vec3 feet = mc.player.getPosition(context.tickCounter().getGameTimeDeltaPartialTick(false));
                org.pioneers.utility.core.HitRange.render(sink, feet.x, feet.y, feet.z, Utility.GAME.reach(), Utility.GAME.spearReach(),
                        mc.hitResult != null && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY);
            }
            buffers.endBatch(type);
        }
        buffers.endLastBatch();
    }

    private static void vertex(VertexConsumer out, PoseStack pose, Vec3 v, int argb) {
        out.addVertex(pose.last(), (float) v.x, (float) v.y, (float) v.z).setColor(argb);
    }
}
