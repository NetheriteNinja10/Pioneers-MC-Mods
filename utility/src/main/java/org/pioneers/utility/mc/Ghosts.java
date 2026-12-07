package org.pioneers.utility.mc;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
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
    private static ResourceLocation white;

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
        EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        if (!(renderer instanceof PlayerRenderer playerRenderer)) return null;
        PlayerModel<AbstractClientPlayer> model = playerRenderer.getModel();
        model.young = false;
        model.riding = player.isPassenger();
        model.crouching = player.isCrouching();
        model.attackTime = player.getAttackAnim(1);
        float headYaw = Mth.wrapDegrees(player.yHeadRot - player.yBodyRot);
        model.setupAnim(player, player.walkAnimation.position(), player.walkAnimation.speed(), player.tickCount,
                headYaw, player.getXRot());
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

    static void render(Minecraft mc, PoseStack pose, MultiBufferSource buffers, Vec3 camera) {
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

    private static void draw(Ghost g, Vec3 at, PoseStack pose, MultiBufferSource buffers, Vec3 camera, int colour,
            float spread) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(white()));
        pose.pushPose();
        pose.translate(at.x - camera.x, at.y - camera.y - (g.crouching ? 0.125 : 0), at.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - g.bodyYaw));
        // the same placement the living entity renderer uses
        pose.scale(-0.9375f, -0.9375f, 0.9375f);
        pose.translate(0, -1.501f, 0);
        for (Limb limb : g.limbs) {
            limb.part.loadPose(limb.pose);
            boolean visible = limb.part.visible;
            limb.part.visible = true;
            pose.pushPose();
            pose.translate(limb.drift.x * spread, -limb.drift.y * spread, limb.drift.z * spread);
            limb.part.render(pose, out, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, colour);
            pose.popPose();
            limb.part.visible = visible;
        }
        pose.popPose();
    }

    private static ResourceLocation white() {
        if (white == null) {
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixelRGBA(0, 0, -1);
            white = ResourceLocation.fromNamespaceAndPath(Utility.ID, "white");
            Minecraft.getInstance().getTextureManager().register(white, new DynamicTexture(image));
        }
        return white;
    }
}
