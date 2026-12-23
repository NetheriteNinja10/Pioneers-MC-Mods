package org.pioneers.utility.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Custom armor trims: what a player picks for each item group. Two things are granted by the admin, separately: trim
 * colours (one colour, or one for each of the 8 shades a trim picture has) and a glowing aura around the trim. What a
 * player picks is shared with the others through player sync, but only the sync server's grants make it count, there
 * and here.
 */
public final class Trims {
    /** colour: RRGGBB, or -1 for the trim's own colour; strength 0..1; size relative to the usual */
    public record Aura(int colour, float strength, float size) {
    }

    /**
     * What one group's armor gets, with the item ids or patterns it is worn on. colour: RRGGBB or -1 for none, colour2:
     * a second one to fade into or -1; shades: 8 colours lightest first, or empty; aura: or null. Same limits as the
     * server.
     */
    public record Entry(int colour, int colour2, List<Integer> shades, Aura aura, List<String> items) {
    }

    static final int MOST = 8, MOST_ITEMS = 64, SHADES = 8;
    private static final Pattern ITEM = Pattern.compile("[a-z0-9_.:/*-]{1,80}");

    private Trims() {
    }

    /** the player's own: those of the groups with something switched on that the account has been granted */
    public static List<Entry> own() {
        List<Entry> out = new ArrayList<>();
        boolean colours = Sync.granted(), auras = Sync.auraGranted();
        if (!colours && !auras) return out;
        for (Config.ItemGroup g : ItemGroups.all()) {
            Config.TrimStyle t = g.trim;
            boolean coloured = colours && t.enabled, glowing = auras && t.aura;
            if (!coloured && !glowing || g.items.isEmpty() || out.size() >= MOST) continue;
            List<String> items = g.items.stream().filter(i -> ITEM.matcher(i).matches()).limit(MOST_ITEMS).toList();
            if (items.isEmpty()) continue;
            int colour = -1, colour2 = -1;
            List<Integer> shades = List.of();
            if (coloured && t.perShade) {
                shades = Arrays.stream(t.shades()).boxed().toList();
            } else if (coloured) {
                colour = t.colour & 0xFFFFFF;
                colour2 = (t.colour2 >>> 24) == 0 ? -1 : t.colour2 & 0xFFFFFF;
            }
            Aura aura = glowing ? new Aura((t.auraColour >>> 24) == 0 ? -1 : t.auraColour & 0xFFFFFF,
                    clamp(t.auraStrength, 0.1f, 1f), clamp(t.auraSize, 0.3f, 2.5f)) : null;
            out.add(new Entry(colour, colour2, shades, aura, items));
        }
        return out;
    }

    public static JsonArray share(List<Entry> entries) {
        JsonArray out = new JsonArray();
        for (Entry e : entries) {
            JsonObject o = new JsonObject();
            // versions from before the shades still show one of them
            int colour = e.shades().isEmpty() ? e.colour() : e.shades().get(3);
            if (colour >= 0) o.addProperty("colour", colour);
            if (e.colour2() >= 0) o.addProperty("colour2", e.colour2());
            if (!e.shades().isEmpty()) o.add("shades", Config.GSON.toJsonTree(e.shades()));
            if (e.aura() != null) {
                JsonObject a = new JsonObject();
                if (e.aura().colour() >= 0) a.addProperty("colour", e.aura().colour());
                a.addProperty("strength", e.aura().strength());
                a.addProperty("size", e.aura().size());
                o.add("aura", a);
            }
            o.add("items", Config.GSON.toJsonTree(e.items()));
            out.add(o);
        }
        return out;
    }

    /**
     * What another player shares, held to the limits and to what they are granted; anything out of the ordinary is left
     * out.
     */
    static List<Entry> parse(JsonElement from, boolean colours, boolean auras) {
        List<Entry> out = new ArrayList<>();
        if (from == null || !from.isJsonArray()) return out;
        for (JsonElement e : from.getAsJsonArray()) {
            if (out.size() >= MOST) break;
            try {
                JsonObject o = e.getAsJsonObject();
                int colour = -1, colour2 = -1;
                List<Integer> shades = new ArrayList<>();
                if (colours && o.has("shades")) {
                    for (JsonElement shade : o.getAsJsonArray("shades")) shades.add(shade.getAsInt() & 0xFFFFFF);
                    if (shades.size() != SHADES) shades.clear();
                }
                if (colours && shades.isEmpty() && o.has("colour")) {
                    colour = o.get("colour").getAsInt() & 0xFFFFFF;
                    if (o.has("colour2")) colour2 = o.get("colour2").getAsInt() & 0xFFFFFF;
                }
                Aura aura = null;
                if (auras && o.has("aura")) {
                    JsonObject a = o.getAsJsonObject("aura");
                    aura = new Aura(a.has("colour") ? a.get("colour").getAsInt() & 0xFFFFFF : -1,
                            clamp(a.get("strength").getAsFloat(), 0.1f, 1f), clamp(a.get("size").getAsFloat(), 0.3f, 2.5f));
                }
                if (colour < 0 && shades.isEmpty() && aura == null) continue;
                List<String> items = new ArrayList<>();
                for (JsonElement i : o.getAsJsonArray("items")) {
                    String id = i.getAsString();
                    if (items.size() < MOST_ITEMS && ITEM.matcher(id).matches()) items.add(id);
                }
                if (!items.isEmpty()) out.add(new Entry(colour, colour2, List.copyOf(shades), aura, List.copyOf(items)));
            } catch (RuntimeException ignored) {
                // a malformed entry is skipped
            }
        }
        return out;
    }

    private static float clamp(float v, float least, float most) {
        return v >= least ? Math.min(v, most) : least;
    }

    /** What armor of this item gets: another player's when other is their id, else ours. Null for nothing. */
    public static Entry look(String other, String item) {
        for (Entry e : other == null ? own() : Sync.trims(other)) {
            for (String pattern : e.items()) {
                if (ItemGroups.matches(pattern, item)) return e;
            }
        }
        return null;
    }

    /** the one colour of an entry at this moment, as ARGB; 0 when it has none */
    public static int tint(Entry e, long now) {
        if (e == null || e.colour() < 0) return 0;
        if (e.colour2() < 0) return 0xFF000000 | e.colour();
        float t = 0.5f + 0.5f * (float) Math.sin(now / 900.0);
        return 0xFF000000 | mix(e.colour(), e.colour2(), t);
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }
}
