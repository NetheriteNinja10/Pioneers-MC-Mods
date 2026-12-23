package org.pioneers.utility.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The colour of the enchantment shimmer. Each player has their own: yours on your things, and through player sync other
 * players' on theirs. This is the part that does not depend on the game; the adapters decide where a look applies.
 */
public final class Glints {
    /** how one glint looks; equal looks are painted the same */
    public record Look(Config.GlintColours colours, int colour, int colour2, float brightness) {
    }

    private static final float LEAST = 0.2f, MOST_OWN = 2f, MOST_SHARED = 1.5f;
    /** how often the colours repeat across the texture; whole numbers, so that it still tiles */
    private static final int REPEATS = 4;

    private Glints() {
    }

    /** the player's own look, or null while the game's glint is kept */
    public static Look own() {
        Config.Glint g = Config.data.glint;
        return g.enabled ? clean(g.colours, g.colour, g.colour2, g.brightness, MOST_OWN) : null;
    }

    private static Look clean(Config.GlintColours colours, int colour, int colour2, float brightness, float most) {
        return new Look(colours == null ? Config.GlintColours.ONE : colours, colour & 0xFFFFFF, colour2 & 0xFFFFFF,
                Float.isFinite(brightness) ? Math.max(LEAST, Math.min(most, brightness)) : 1);
    }

    /** what goes into a shared profile */
    static JsonObject share(Look look) {
        JsonObject out = new JsonObject();
        out.addProperty("colours", look.colours().name());
        out.addProperty("colour", look.colour());
        out.addProperty("colour2", look.colour2());
        out.addProperty("brightness", Math.min(MOST_SHARED, look.brightness()));
        return out;
    }

    /** a look out of another player's profile, held to the limits; null when there is none to use */
    static Look shared(JsonElement from) {
        if (from == null || !from.isJsonObject()) return null;
        try {
            JsonObject json = from.getAsJsonObject();
            return clean(Config.GlintColours.valueOf(json.get("colours").getAsString()), json.get("colour").getAsInt(),
                    json.get("colour2").getAsInt(), json.get("brightness").getAsFloat(), MOST_SHARED);
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    /**
     * The game's glint texture in a look's colours: how bright each pixel is stays, the colour is the look's.
     * Pixels are ARGB, row by row.
     */
    public static int[] paint(int[] from, int width, int height, Look look) {
        int[] out = new int[from.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = from[y * width + x];
                int strength = Math.max(pixel >> 16 & 0xFF, Math.max(pixel >> 8 & 0xFF, pixel & 0xFF));
                float along = ((float) x / width + (float) y / height) * REPEATS % 1;
                int colour = switch (look.colours()) {
                    case ONE -> look.colour();
                    case TWO -> ItemStyles.mix(look.colour(), look.colour2(),
                            (float) (0.5 - 0.5 * Math.cos(along * 2 * Math.PI))) & 0xFFFFFF;
                    case RAINBOW -> java.awt.Color.HSBtoRGB(along, 0.8f, 1) & 0xFFFFFF;
                };
                float light = strength / 255f * look.brightness();
                int red = Math.min(255, Math.round((colour >> 16 & 0xFF) * light));
                int green = Math.min(255, Math.round((colour >> 8 & 0xFF) * light));
                int blue = Math.min(255, Math.round((colour & 0xFF) * light));
                out[y * width + x] = pixel & 0xFF000000 | red << 16 | green << 8 | blue;
            }
        }
        return out;
    }
}
