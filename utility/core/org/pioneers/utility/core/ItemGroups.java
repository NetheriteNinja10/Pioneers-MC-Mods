package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Named sets of items, used by border and tooltip rules and by item sizes. */
public final class ItemGroups {
    /** how an item size entry names a group instead of an item; item ids cannot contain it */
    public static final String KEY = "#";
    public static final int MOST_GROUPS = 64, MOST_ENTRIES = 2000;

    private ItemGroups() {
    }

    public static List<Config.ItemGroup> all() {
        if (Config.data.groups == null) Config.data.groups = new ArrayList<>();
        Config.data.groups.removeIf(g -> g == null);
        for (Config.ItemGroup g : Config.data.groups) {
            if (g.name == null) g.name = "";
            if (g.items == null) g.items = new ArrayList<>();
            if (g.trim == null) g.trim = new Config.TrimStyle();
        }
        return Config.data.groups;
    }

    /** the group of this name (case does not matter), or null */
    public static Config.ItemGroup find(String name) {
        if (name == null) return null;
        for (Config.ItemGroup g : all()) {
            if (name.trim().equalsIgnoreCase(g.name)) return g;
        }
        return null;
    }

    public static boolean contains(Config.ItemGroup group, String id) {
        return group != null && group.items != null && pattern(group, id) != null;
    }

    /** the entry of the group that takes this item in (an id or a pattern), or null */
    public static String pattern(Config.ItemGroup group, String id) {
        if (group == null || group.items == null) return null;
        for (String entry : group.items) {
            if (matches(entry, id)) return entry;
        }
        return null;
    }

    static boolean matches(String entry, String id) {
        if (entry == null || entry.isEmpty() || id == null) return false;
        int colon = id.indexOf(':');
        boolean named = entry.indexOf(':') >= 0;
        if (entry.indexOf('*') >= 0) return glob(entry, named ? id : id.substring(colon + 1));
        if (named) return id.equals(entry);
        return colon == 9 && id.length() == 10 + entry.length() && id.startsWith("minecraft:") && id.endsWith(entry);
    }

    /** * stands for any run of characters */
    static boolean glob(String pattern, String text) {
        int p = 0, t = 0, star = -1, mark = 0;
        while (t < text.length()) {
            if (p < pattern.length() && pattern.charAt(p) == '*') {
                star = p++;
                mark = t;
            } else if (p < pattern.length() && pattern.charAt(p) == text.charAt(t)) {
                p++;
                t++;
            } else if (star >= 0) {
                p = star + 1;
                t = ++mark;
            } else {
                return false;
            }
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') p++;
        return p == pattern.length();
    }

    /** an id as it is stored: lower case, and with minecraft: unless it is a pattern or names another mod */
    public static String normal(String entry) {
        String e = entry.trim().toLowerCase(Locale.ROOT);
        if (e.isEmpty() || e.indexOf(':') >= 0 || e.indexOf('*') >= 0) return e;
        return "minecraft:" + e;
    }

    /** an item to stand for the group in lists: its first item, or the first one a pattern finds */
    public static Game.Stack icon(Game game, Config.ItemGroup group) {
        if (group == null || group.items == null) return Game.Stack.EMPTY;
        for (String entry : group.items) {
            if (entry.indexOf('*') >= 0) continue;
            Game.Stack s = game.stackOf(entry);
            if (!s.empty()) return s;
        }
        for (String entry : group.items) {
            if (entry.indexOf('*') < 0) continue;
            for (String id : game.itemIds()) if (matches(entry, id)) return game.stackOf(id);
        }
        return Game.Stack.EMPTY;
    }

    /** the size set for an item: its own, or that of the first group that has it; null for none */
    public static Float size(Map<String, Float> sizes, String id) {
        Float own = sizes.get(id);
        if (own != null) return own;
        for (Map.Entry<String, Float> e : sizes.entrySet()) {
            if (e.getKey().startsWith(KEY) && contains(find(e.getKey().substring(KEY.length())), id)) return e.getValue();
        }
        return null;
    }

    /** a name no other group has */
    public static String freeName(String wanted) {
        boolean given = wanted != null && !wanted.isBlank();
        String base = given ? wanted.trim() : "Group";
        if (given && find(base) == null) return base;
        for (int i = 1; ; i++) {
            if (find(base + " " + i) == null) return base + " " + i;
        }
    }

    public static Config.ItemGroup create(String name) {
        if (all().size() >= MOST_GROUPS) return null;
        Config.ItemGroup g = new Config.ItemGroup();
        g.name = freeName(name);
        all().add(g);
        return g;
    }

    /** renames a group, and the rules and sizes that name it; false when the name is empty or taken */
    public static boolean rename(Config.ItemGroup group, String to) {
        String next = to == null ? "" : to.trim();
        Config.ItemGroup other = find(next);
        if (next.isEmpty() || (other != null && other != group)) return false;
        String old = group.name;
        group.name = next;
        for (Config.BorderRule r : Config.data.borders.rules) renameRule(r, old, next);
        for (Config.TooltipRule r : Config.data.tooltips.rules) renameRule(r, old, next);
        Map<String, Float> sizes = Config.data.view.sizes, moved = new LinkedHashMap<>();
        for (Map.Entry<String, Float> e : sizes.entrySet()) {
            moved.put(e.getKey().equalsIgnoreCase(KEY + old) ? KEY + next : e.getKey(), e.getValue());
        }
        sizes.clear();
        sizes.putAll(moved);
        return true;
    }

    private static void renameRule(Config.Rule r, String old, String next) {
        if (r.by == Config.MatchBy.GROUP && old.equalsIgnoreCase(r.match)) r.match = next;
    }

    /** removes the group and everything that was set for it */
    public static void delete(Config.ItemGroup group) {
        all().remove(group);
        Config.data.borders.rules.removeIf(r -> r.by == Config.MatchBy.GROUP && group.name.equalsIgnoreCase(r.match));
        Config.data.tooltips.rules.removeIf(r -> r.by == Config.MatchBy.GROUP && group.name.equalsIgnoreCase(r.match));
        Config.data.view.sizes.keySet().removeIf(k -> k.equalsIgnoreCase(KEY + group.name));
    }

    /** the rule that styles this group, made from the global style when there is none yet */
    public static Config.BorderRule borderRule(Config.ItemGroup group) {
        for (Config.BorderRule r : Config.data.borders.rules) {
            if (r.by == Config.MatchBy.GROUP && group.name.equalsIgnoreCase(r.match)) return r;
        }
        Config.BorderRule r = new Config.BorderRule();
        r.by = Config.MatchBy.GROUP;
        r.match = group.name;
        r.style = Config.GSON.fromJson(Config.GSON.toJson(Config.data.borders.style), Config.BorderStyle.class);
        Config.data.borders.rules.add(r);
        return r;
    }

    public static Config.TooltipRule tooltipRule(Config.ItemGroup group) {
        for (Config.TooltipRule r : Config.data.tooltips.rules) {
            if (r.by == Config.MatchBy.GROUP && group.name.equalsIgnoreCase(r.match)) return r;
        }
        Config.TooltipRule r = new Config.TooltipRule();
        r.by = Config.MatchBy.GROUP;
        r.match = group.name;
        r.style = Config.GSON.fromJson(Config.GSON.toJson(Config.data.tooltips.style), Config.TooltipStyle.class);
        Config.data.tooltips.rules.add(r);
        return r;
    }
}
