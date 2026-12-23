package org.pioneers.beta.avatar;

import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.pioneers.beta.client.Textures;
import org.pioneers.beta.skin.PlayerModel;

/** Draws the avatar's parts where the game has just drawn the player's own model. */
public final class Draw {
    private static final List<String> uploaded = new ArrayList<>();
    private static final FloatBuffer colour = BufferUtils.createFloatBuffer(16);

    private record Pass(BipedEntityModel model, boolean textured, boolean glowing, float[] base, boolean armOnly) {
    }

    private Draw() {
    }

    static void release() {
        uploaded.forEach(Textures::drop);
        uploaded.clear();
    }

    /** in the model's space, after the game's own parts */
    public static void body(BipedEntityModel model, float scale, float delta) {
        if (!Avatars.worn()) return;
        // the game draws the model again, untextured, to flash it red when hurt
        boolean textured = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        if (textured) Avatars.beforeDraw(delta, "RENDER");
        draw(model, scale, textured, false);
        if (textured) Avatars.afterDraw(delta, "RENDER");
    }

    /** the arm in first person */
    public static void arm(BipedEntityModel model, float scale, float delta) {
        if (!Avatars.worn()) return;
        Avatars.beforeDraw(delta, "FIRST_PERSON");
        draw(model, scale, true, true);
        Avatars.afterDraw(delta, "FIRST_PERSON");
    }

    private static void draw(BipedEntityModel model, float scale, boolean textured, boolean armOnly) {
        Avatar avatar = Avatars.avatar;
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        upload(avatar);
        colour.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, colour);
        float[] base = {colour.get(0), colour.get(1), colour.get(2), colour.get(3)};
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean normalise = GL11.glIsEnabled(GL11.GL_NORMALIZE), lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_NORMALIZE);
        GL11.glDisable(GL11.GL_CULL_FACE);
        if (textured) {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }

        GL11.glPushMatrix();
        // from the game's model space to Blockbench's: up is up, the feet are at nothing, and a unit is a pixel
        GL11.glTranslatef(0, 24 * scale, 0);
        GL11.glScalef(-scale, -scale, scale);
        part(avatar, avatar.root, new Pass(model, textured, false, base, armOnly), 1, 1, 1, 1, !armOnly);
        if (textured) {
            GL11.glDisable(GL11.GL_LIGHTING);
            part(avatar, avatar.root, new Pass(model, true, true, base, armOnly), 1, 1, 1, 1, !armOnly);
            if (lighting) GL11.glEnable(GL11.GL_LIGHTING);
        }
        GL11.glPopMatrix();

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);
        if (textured) {
            GL11.glColor4f(base[0], base[1], base[2], base[3]);
            if (!blend) GL11.glDisable(GL11.GL_BLEND);
        }
        if (cull) GL11.glEnable(GL11.GL_CULL_FACE);
        if (!normalise) GL11.glDisable(GL11.GL_NORMALIZE);
    }

    private static void upload(Avatar avatar) {
        for (BbModel.Texture texture : avatar.textures) {
            if (texture.id != 0) continue;
            BufferedImage picture = texture.picture;
            int w = picture.getWidth(), h = picture.getHeight();
            String key = Textures.put("avatar/" + uploaded.size(), w, h, picture.getRGB(0, 0, w, h, null, 0, w));
            uploaded.add(key);
            texture.id = Textures.id(key);
        }
    }

    private static void part(Avatar avatar, Part part, Pass pass, float r, float g, float b, float a, boolean drawing) {
        if (!part.shown() || part.type == Part.Type.NOT_ON_PLAYER) return;
        if (pass.armOnly && part.type == Part.Type.RIGHT_ARM) drawing = true;

        float[] resting = part.scriptRot != null ? part.scriptRot : part.rotation;
        float rx = resting[0] + part.animRot[0], ry = resting[1] + part.animRot[1], rz = resting[2] + part.animRot[2];
        if (part.offsetRot != null) {
            rx += part.offsetRot[0];
            ry += part.offsetRot[1];
            rz += part.offsetRot[2];
        }
        float tx = part.animPos[0], ty = part.animPos[1], tz = part.animPos[2];
        if (part.scriptPos != null) {
            tx += part.scriptPos[0];
            ty += part.scriptPos[1];
            tz += part.scriptPos[2];
        }
        ModelPart follows = pass.armOnly && part.type != Part.Type.RIGHT_ARM ? null : follows(pass.model, part.type);
        if (follows != null) {
            float[] rest = restingPivot(pass.model, part.type);
            rx -= (float) Math.toDegrees(follows.pitch);
            ry -= (float) Math.toDegrees(follows.yaw);
            rz += (float) Math.toDegrees(follows.roll);
            tx -= follows.pivotX - rest[0];
            ty -= follows.pivotY - rest[1];
            tz += follows.pivotZ - rest[2];
        }
        float sx = part.animScale[0], sy = part.animScale[1], sz = part.animScale[2];
        if (part.scriptScale != null) {
            sx *= part.scriptScale[0];
            sy *= part.scriptScale[1];
            sz *= part.scriptScale[2];
        }
        r *= part.colour[0];
        g *= part.colour[1];
        b *= part.colour[2];
        a *= part.opacity;

        GL11.glPushMatrix();
        float[] o = part.origin;
        GL11.glTranslatef(o[0] + tx, o[1] + ty, o[2] + tz);
        if (rz != 0) GL11.glRotatef(rz, 0, 0, 1);
        if (ry != 0) GL11.glRotatef(ry, 0, 1, 0);
        if (rx != 0) GL11.glRotatef(rx, 1, 0, 0);
        if (sx != 1 || sy != 1 || sz != 1) GL11.glScalef(sx, sy, sz);
        GL11.glTranslatef(-o[0], -o[1], -o[2]);
        if (drawing && !part.faces.isEmpty()) faces(avatar, part, pass, r, g, b, a);
        for (Part child : part.children) part(avatar, child, pass, r, g, b, a, drawing);
        GL11.glPopMatrix();
    }

    private static void faces(Avatar avatar, Part part, Pass pass, float r, float g, float b, float a) {
        if (pass.glowing) GL11.glColor4f(r, g, b, a * pass.base[3]);
        else if (pass.textured) GL11.glColor4f(pass.base[0] * r, pass.base[1] * g, pass.base[2] * b, pass.base[3] * a);
        int first = avatar.textureBase.getOrDefault(part, 0);
        for (Part.Face face : part.faces) {
            BbModel.Texture texture = avatar.textures.get(first + face.texture());
            if (pass.glowing) {
                if (texture.glow == null) continue;
                texture = texture.glow;
            } else if (texture.name.endsWith("_e")) {
                continue;
            }
            if (pass.textured) GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            Part.Corner[] corners = face.corners();
            GL11.glBegin(corners.length == 4 ? GL11.GL_QUADS : GL11.GL_POLYGON);
            GL11.glNormal3f(face.nx(), face.ny(), face.nz());
            for (Part.Corner c : corners) {
                GL11.glTexCoord2f(c.u(), c.v());
                GL11.glVertex3f(c.x(), c.y(), c.z());
            }
            GL11.glEnd();
        }
    }

    private static ModelPart follows(BipedEntityModel model, Part.Type type) {
        return switch (type) {
            case HEAD -> model.head;
            case BODY -> model.body;
            case LEFT_ARM -> model.leftArm;
            case RIGHT_ARM -> model.rightArm;
            case LEFT_LEG -> model.leftLeg;
            case RIGHT_LEG -> model.rightLeg;
            default -> null;
        };
    }

    /** where the game puts that part when it is standing still */
    private static float[] restingPivot(BipedEntityModel model, Part.Type type) {
        float armY = model instanceof PlayerModel p && p.slim ? 2.5f : 2;
        return switch (type) {
            case LEFT_ARM -> new float[]{5, armY, 0};
            case RIGHT_ARM -> new float[]{-5, armY, 0};
            case LEFT_LEG -> new float[]{2, 12, 0};
            case RIGHT_LEG -> new float[]{-2, 12, 0};
            default -> new float[]{0, 0, 0};
        };
    }
}
