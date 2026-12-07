package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.pioneers.utility.core.Config;

/**
 * Frozen, tinted copies of a player model, depth-tested like any entity: totem pop chams and the pearl ghost. The
 * chams behaviour follows Walksy's TotemPopChams (MIT); this is an independent implementation.
 */
public final class Ghosts {
    private record Limb(ModelPart part, PartPose pose, Vec3 drift) {
    }

    private record Ghost(Vec3 pos, float bodyYaw, boolean crouching, List<Limb> limbs, long born) {
    }

    private static final List<Ghost> POPS = new ArrayList<>();
    private static Identifier white;

    private Ghosts() {
    }

    static void clear() {
        POPS.clear();
    }

    public static int count() {
        return POPS.size();
    }

    public static void totemPopped(AbstractClientPlayer player) {
        Config.Chams cfg = Config.data.chams;
        if (!cfg.enabled || !cfg.who.allows(player == Minecraft.getInstance().player) || POPS.size() > 32) return;
        Ghost ghost = capture(player);
        if (ghost != null) POPS.add(ghost);
    }

    private static Ghost capture(AbstractClientPlayer player) {
        @SuppressWarnings("unchecked")
        AvatarRenderer<AbstractClientPlayer> renderer = (AvatarRenderer<AbstractClientPlayer>) (Object) Minecraft
                .getInstance().getEntityRenderDispatcher().getRenderer(player);
        PlayerModel model = renderer.getModel();
        AvatarRenderState state = renderer.createRenderState();
        renderer.extractRenderState(player, state, 1);
        model.setupAnim(state);
        Random random = new Random();
        List<Limb> limbs = new ArrayList<>();
        for (ModelPart part : new ModelPart[] {model.head, model.body, model.leftArm, model.rightArm, model.leftLeg,
                model.rightLeg}) {
            double angle = random.nextDouble() * Math.PI * 2;
            limbs.add(new Limb(part, part.storePose(),
                    new Vec3(Math.cos(angle), random.nextDouble() - 0.3, Math.sin(angle))));
        }
        return new Ghost(player.position(), player.yBodyRot, player.isCrouching(), limbs, System.currentTimeMillis());
    }

    static void render(Minecraft mc, PoseStack pose, SubmitNodeCollector buffers, Vec3 camera) {
        Config.Chams cfg = Config.data.chams;
        long now = System.currentTimeMillis();
        POPS.removeIf(g -> now - g.born > cfg.seconds * 1000);
        for (Ghost g : POPS) {
            float age = (now - g.born) / (cfg.seconds * 1000);
            float alpha = (cfg.colour >>> 24) / 255f * (cfg.fade ? 1 - age : 1);
            int colour = cfg.colour & 0xFFFFFF | (int) (alpha * 255) << 24;
            draw(g, g.pos.add(0, cfg.rise * age, 0), pose, buffers, camera, colour,
                    cfg.disperse ? cfg.disperseDistance * age : 0);
        }
        // where a freshly pearled player can actually be hit
        if (Config.data.fixes.pearlGhost) {
            for (AbstractClientPlayer p : Tracker.snapped(mc)) {
                Ghost g = capture(p);
                if (g != null) draw(g, p.position(), pose, buffers, camera, 0x60FFFFFF, 0);
            }
        }
    }

    private static void draw(Ghost g, Vec3 at, PoseStack pose, SubmitNodeCollector buffers, Vec3 camera, int colour,
            float spread) {
        pose.pushPose();
        pose.translate(at.x - camera.x, at.y - camera.y - (g.crouching ? 0.125 : 0), at.z - camera.z);
        pose.rotateDegrees(Axis.YP, 180 - g.bodyYaw);
        // the same placement the living entity renderer uses
        pose.scale(-0.9375f, -0.9375f, 0.9375f);
        pose.translate(0, -1.501f, 0);
        for (Limb limb : g.limbs) {
            pose.pushPose();
            pose.translate(limb.drift.x * spread, -limb.drift.y * spread, limb.drift.z * spread);
            // drawn when the collector runs, so the frozen pose is applied right there and undone again
            buffers.submitCustomGeometry(pose, RenderTypes.entityTranslucent(white()), (placed, out) -> {
                PartPose before = limb.part.storePose();
                boolean visible = limb.part.visible;
                limb.part.loadPose(limb.pose);
                limb.part.visible = true;
                PoseStack local = new PoseStack();
                local.last().set(placed);
                limb.part.render(local, out, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, colour);
                limb.part.loadPose(before);
                limb.part.visible = visible;
            });
            pose.popPose();
        }
        pose.popPose();
    }

    private static Identifier white() {
        if (white == null) {
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixel(0, 0, -1);
            white = Identifier.fromNamespaceAndPath(Utility.ID, "white");
            Minecraft.getInstance().getTextureManager().register(white, new DynamicTexture(() -> "pioneers white", image));
        }
        return white;
    }
}
