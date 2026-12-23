package org.pioneers.beta.avatar;

import java.util.ArrayList;
import java.util.List;

/** A group, cube or mesh of a model: what the file says, plus what the script and animations have changed. */
final class Part {
    /** the vanilla body part a part's name makes it follow, or a place it is not drawn */
    enum Type {
        NONE, HEAD, BODY, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG, NOT_ON_PLAYER;

        static Type of(String name) {
            // the same names Figura gives these meanings
            if (name.startsWith("Head") && !name.startsWith("HeadsUpDisplay")) return HEAD;
            if (name.startsWith("Body")) return BODY;
            if (name.startsWith("LeftArm")) return LEFT_ARM;
            if (name.startsWith("RightArm")) return RIGHT_ARM;
            if (name.startsWith("LeftLegging") || name.startsWith("RightLegging")) return NONE;
            if (name.startsWith("LeftLeg")) return LEFT_LEG;
            if (name.startsWith("RightLeg")) return RIGHT_LEG;
            for (String hidden : new String[]{"WORLD", "World", "HUD", "Hud", "HeadsUpDisplay", "SKULL", "Skull", "PORTRAIT",
                    "Portrait", "ARROW", "Arrow", "TRIDENT", "Trident", "ITEM", "Item"}) {
                if (name.startsWith(hidden)) return NOT_ON_PLAYER;
            }
            return NONE;
        }
    }

    record Corner(float x, float y, float z, float u, float v) {
    }

    record Face(int texture, float nx, float ny, float nz, Corner[] corners) {
    }

    final int id;
    final String name;
    Type type;
    /** pivot and resting rotation, in Blockbench's space and degrees */
    final float[] origin = new float[3];
    final float[] rotation = new float[3];
    boolean visibleInFile = true;
    final List<Face> faces = new ArrayList<>();
    final List<Part> children = new ArrayList<>();
    /** the group's id in the file, which animations refer to */
    String uuid = "";

    // the script's changes
    Boolean visible;
    float[] scriptRot, scriptPos, scriptScale, offsetRot;
    float[] colour = {1, 1, 1};
    float opacity = 1;

    // this frame's animation offsets
    final float[] animRot = new float[3];
    final float[] animPos = new float[3];
    final float[] animScale = {1, 1, 1};

    Part(int id, String name) {
        this.id = id;
        this.name = name;
        type = Type.of(name);
    }

    boolean shown() {
        return visible != null ? visible : visibleInFile;
    }

    void rest() {
        for (int i = 0; i < 3; i++) {
            animRot[i] = 0;
            animPos[i] = 0;
            animScale[i] = 1;
        }
    }
}
