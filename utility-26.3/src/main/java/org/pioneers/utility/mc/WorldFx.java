package org.pioneers.utility.mc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import org.pioneers.utility.core.Fx;

/** Draws the effect ribbons and ghosts into the world, depth-tested. */
final class WorldFx {
    private WorldFx() {
    }

    static void render(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        SubmitNodeCollector collector = context.submitNodeCollector();
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        Ghosts.render(mc, pose, collector, camera);
        if (Fx.count() > 0 || org.pioneers.utility.core.HitRange.active()) {
            Vec3 feet = mc.player == null || mc.getCameraEntity() != mc.player ? null
                    : mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            float reach = Utility.GAME.reach(), spear = Utility.GAME.spearReach();
            boolean canHit = mc.hitResult != null && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY;
            collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (at, out) -> {
                    Fx.Sink sink = (x1, y1, z1, x2, y2, z2, width, argb) -> {
                        Vec3 a = new Vec3(x1 - camera.x, y1 - camera.y, z1 - camera.z);
                        Vec3 b = new Vec3(x2 - camera.x, y2 - camera.y, z2 - camera.z);
                        // widen the ribbon sideways as seen from the camera
                        Vec3 side = b.subtract(a).cross(a).normalize().scale(width / 2);
                        vertex(out, at, a.add(side), argb);
                        vertex(out, at, a.subtract(side), argb);
                        vertex(out, at, b.subtract(side), argb);
                        vertex(out, at, b.add(side), argb);
                    };
                    Fx.render(sink);
                    if (feet != null) org.pioneers.utility.core.HitRange.render(sink, feet.x, feet.y, feet.z, reach, spear, canHit);
            });
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vec3 v, int argb) {
        out.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(argb);
    }
}
