package org.pioneers.utility.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The custom trim colour: an account the admin has granted it to picks a colour for each item group, and armor of
 * that group is drawn with its trim in that colour. What a player picks is shared with the others through player
 * sync, but only the sync server's grant makes it count, there and here.
 */
public final class Trims {
    /** one colour (RRGGBB), a second to fade into or -1, and the item ids or patterns it is worn on; same limits as the server */
    public record Entry(int colour, int colour2, List<String> items) {
    }

    static final int MOST = 8, MOST_ITEMS = 64;
    private static final Pattern ITEM = Pattern.compile("[a-z0-9_.:/*-]{1,80}");

    private Trims() {
    }

    /** the player's own colours: those of the groups that have one switched on, and only with a grant */
    public static List<Entry> own() {
        List<Entry> out = new ArrayList<>();
        if (!Sync.granted()) return out;
        for (Config.ItemGroup g : ItemGroups.all()) {
            Config.TrimStyle t = g.trim;
            if (!t.enabled || g.items.isEmpty() || out.size() >= MOST) continue;
            List<String> items = g.items.stream().filter(i -> ITEM.matcher(i).matches()).limit(MOST_ITEMS).toList();
            if (!items.isEmpty()) out.add(new Entry(t.colour & 0xFFFFFF, (t.colour2 >>> 24) == 0 ? -1 : t.colour2 & 0xFFFFFF, items));
        }
        return out;
    }

    public static JsonArray share(List<Entry> entries) {
        JsonArray out = new JsonArray();
        for (Entry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty("colour", e.colour());
            if (e.colour2() >= 0) o.addProperty("colour2", e.colour2());
            o.add("items", Config.GSON.toJsonTree(e.items()));
            out.add(o);
        }
        return out;
    }

    /** what another player shares, held to the limits; anything out of the ordinary is left out */
    static List<Entry> parse(JsonElement from) {
        List<Entry> out = new ArrayList<>();
        if (from == null || !from.isJsonArray()) return out;
        for (JsonElement e : from.getAsJsonArray()) {
            if (out.size() >= MOST) break;
            try {
                JsonObject o = e.getAsJsonObject();
                int colour = o.get("colour").getAsInt() & 0xFFFFFF;
                int colour2 = o.has("colour2") ? o.get("colour2").getAsInt() & 0xFFFFFF : -1;
                List<String> items = new ArrayList<>();
                for (JsonElement i : o.getAsJsonArray("items")) {
                    String id = i.getAsString();
                    if (items.size() < MOST_ITEMS && ITEM.matcher(id).matches()) items.add(id);
                }
                if (!items.isEmpty()) out.add(new Entry(colour, colour2, List.copyOf(items)));
            } catch (RuntimeException ignored) {
                // a malformed entry is skipped
            }
        }
        return out;
    }

    /** The colour, as ARGB, that armor of this item gets on its trim: another player's when other is their id, else ours. 0 for none. */
    public static int tint(String other, String item, long now) {
        List<Entry> entries = other == null ? own() : Sync.trims(other);
        for (Entry e : entries) {
            for (String pattern : e.items()) {
                if (!ItemGroups.matches(pattern, item)) continue;
                if (e.colour2() < 0) return 0xFF000000 | e.colour();
                float t = 0.5f + 0.5f * (float) Math.sin(now / 900.0);
                return 0xFF000000 | mix(e.colour(), e.colour2(), t);
            }
        }
        return 0;
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }
}
