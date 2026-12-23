package org.pioneers.utility.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;

/** The picture of a particle, taken from the game's own particle definitions. */
final class ParticleIcons {
    private static final Map<String, String> TEXTURES = new HashMap<>();

    private ParticleIcons() {
    }

    private static String texture(Game game, String id) {
        if (TEXTURES.containsKey(id)) return TEXTURES.get(id);
        String texture = null;
        int colon = id.indexOf(':');
        String space = colon < 0 ? "minecraft" : id.substring(0, colon), name = id.substring(colon + 1);
        try {
            String json = game.resourceText(space + ":particles/" + name + ".json");
            if (json != null) {
                JsonArray all = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("textures");
                // a third of the way in: the first picture of an animation is often nearly empty
                String picked = all.get(all.size() / 3).getAsString();
                int at = picked.indexOf(':');
                texture = (at < 0 ? "minecraft" : picked.substring(0, at)) + ":textures/particle/"
                        + picked.substring(at + 1) + ".png";
            }
        } catch (RuntimeException e) {
            // a particle without a usable picture just has none
        }
        TEXTURES.put(id, texture);
        return texture;
    }

    /** Draws the particle in a square; a dot stands in for those that have no picture (block pieces and the like). */
    static void draw(Canvas c, Game game, String id, float x, float y, float size, int colour) {
        String texture = texture(game, id);
        boolean tinted = id.endsWith(":dust") || id.endsWith(":dust_color_transition") || id.endsWith(":entity_effect");
        if (texture == null) c.fill(x + size / 2 - 1, y + size / 2 - 1, x + size / 2 + 1, y + size / 2 + 1, 0xFF808080);
        else c.image(texture, x, y, size, size, 0, 0, 1, 1, tinted ? colour | 0xFF000000 : 0xFFFFFFFF);
    }
}
