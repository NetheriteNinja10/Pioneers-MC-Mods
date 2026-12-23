package org.pioneers.beta.skin;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.Quad;
import net.minecraft.client.model.Vertex;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import org.pioneers.beta.avatar.Avatars;
import org.pioneers.beta.avatar.Draw;
import org.pioneers.beta.mixin.ModelPartAccessor;

/**
 * The biped mapped for a 64x64 skin: its own left arm and leg, the outer layers, and 3 pixel arms when slim.
 * The cape keeps the game's mapping, since it is drawn from the 64x32 cape picture.
 */
public class PlayerModel extends BipedEntityModel {
    public final ModelPart jacket;
    public final ModelPart rightSleeve;
    public final ModelPart leftSleeve;
    public final ModelPart rightPants;
    public final ModelPart leftPants;
    public final boolean slim;

    public PlayerModel(boolean slim) {
        super(0.0f);
        this.slim = slim;
        int arm = slim ? 3 : 4;
        float armY = slim ? 2.5f : 2.0f;

        rightArm = part(40, 16, slim ? -2 : -3, -2, -2, arm, 12, 4, 0.0f, -5, armY, 0);
        leftArm = part(32, 48, -1, -2, -2, arm, 12, 4, 0.0f, 5, armY, 0);
        leftLeg = part(16, 48, -2, 0, -2, 4, 12, 4, 0.0f, 2, 12, 0);
        jacket = part(16, 32, -4, 0, -2, 8, 12, 4, 0.25f, 0, 0, 0);
        rightSleeve = part(40, 32, slim ? -2 : -3, -2, -2, arm, 12, 4, 0.25f, -5, armY, 0);
        leftSleeve = part(48, 48, -1, -2, -2, arm, 12, 4, 0.25f, 5, armY, 0);
        rightPants = part(0, 32, -2, 0, -2, 4, 12, 4, 0.25f, -2, 12, 0);
        leftPants = part(0, 48, -2, 0, -2, 4, 12, 4, 0.25f, 2, 12, 0);

        // the parts the game built are still mapped for half this height
        for (ModelPart part : new ModelPart[]{head, hat, body, rightLeg, ears}) tall(part);
    }

    private static ModelPart part(int u, int v, float x, float y, float z, int w, int h, int d, float grow, float px, float py, float pz) {
        ModelPart part = new ModelPart(u, v);
        part.addCuboid(x, y, z, w, h, d, grow);
        part.setPivot(px, py, pz);
        tall(part);
        return part;
    }

    /** halves every v, so that it counts pixels of a picture 64 high */
    private static void tall(ModelPart part) {
        for (Quad quad : ((ModelPartAccessor) part).pioneers$faces()) {
            for (Vertex vertex : quad.vertices) vertex.v *= 0.5f;
        }
    }

    /** set while the model stands for the player at this keyboard, whose avatar it then wears */
    public static boolean own;
    public static float delta;

    @Override
    public void render(float limbAngle, float limbDistance, float animationProgress, float headYaw, float headPitch, float scale) {
        if (!own || !Avatars.worn()) {
            super.render(limbAngle, limbDistance, animationProgress, headYaw, headPitch, scale);
            layers(scale);
            return;
        }
        ModelPart[] parts = {head, hat, body, rightArm, leftArm, rightLeg, leftLeg, jacket, rightSleeve, leftSleeve, rightPants,
                leftPants};
        String[] names = {"head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg", "jacket", "right_sleeve",
                "left_sleeve", "right_pants", "left_pants"};
        boolean[] were = new boolean[parts.length];
        for (int i = 0; i < parts.length; i++) {
            were[i] = parts[i].visible;
            if (Avatars.hides(names[i])) parts[i].visible = false;
        }
        super.render(limbAngle, limbDistance, animationProgress, headYaw, headPitch, scale);
        layers(scale);
        for (int i = 0; i < parts.length; i++) parts[i].visible = were[i];
        Draw.body(this, scale, delta);
    }

    /** the outer layers, posed like the parts under them */
    public void layers(float scale) {
        follow(jacket, body, scale);
        follow(rightSleeve, rightArm, scale);
        follow(leftSleeve, leftArm, scale);
        follow(rightPants, rightLeg, scale);
        follow(leftPants, leftLeg, scale);
    }

    public static void follow(ModelPart layer, ModelPart base, float scale) {
        if (!layer.visible) return;
        layer.setPivot(base.pivotX, base.pivotY, base.pivotZ);
        layer.pitch = base.pitch;
        layer.yaw = base.yaw;
        layer.roll = base.roll;
        layer.render(scale);
    }
}
