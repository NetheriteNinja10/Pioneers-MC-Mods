package org.pioneers.utility.core;

import java.util.Locale;

/** Which border and tooltip style an item gets, and the colours those styles ask for. */
public final class ItemStyles {
    private ItemStyles() {
    }

    /** the border to draw around this item, or null for none */
    public static Config.BorderStyle border(Game.Stack s) {
        Config.Borders cfg = Config.data.borders;
        if (!cfg.enabled || s.empty()) return null;
        Config.ItemRule rule = find(s, false);
        Config.BorderStyle style = rule == null ? cfg.style : rule.border;
        if (style == null || !style.show) return null;
        if (!style.white && style.colourFrom == Config.ColourFrom.ITEM_NAME && (s.colour() & 0xFFFFFF) == 0xFFFFFF) return null;
        return style;
    }

    /** how this item's tooltip looks, or null to leave it as the game draws it */
    public static Config.TooltipStyle tooltip(Game.Stack s) {
        Config.Tooltips cfg = Config.data.tooltips;
        if (!cfg.enabled || s.empty()) return null;
        Config.ItemRule rule = find(s, true);
        Config.TooltipStyle style = rule == null ? cfg.style : rule.tooltip;
        return style == null || !style.show ? null : style;
    }

    /** the highest rule that fits the item and has the wanted look */
    static Config.ItemRule find(Game.Stack s, boolean tooltip) {
        for (Config.ItemRule rule : Config.data.rules) {
            if ((tooltip ? rule.tooltip != null : rule.border != null) && matches(rule, s)) return rule;
        }
        return null;
    }

    static boolean matches(Config.Rule rule, Game.Stack s) {
        String want = rule.match == null ? "" : rule.match.trim().toLowerCase(Locale.ROOT);
        if (want.isEmpty() || rule.by == null) return false;
        return switch (rule.by) {
            case ITEM -> s.id().equals(want.indexOf(':') < 0 ? "minecraft:" + want : want);
            case GROUP -> ItemGroups.contains(ItemGroups.find(want), s.id());
            case NAME -> named(rule, s, want);
            case NAME_IN_GROUP -> rule.group != null && ItemGroups.contains(ItemGroups.find(rule.group), s.id())
                    && named(rule, s, want);
            case COLOUR -> parse(want) == (s.colour() & 0xFFFFFF);
        };
    }

    private static boolean named(Config.Rule rule, Game.Stack s, String want) {
        return s.name().toLowerCase(Locale.ROOT).contains(want)
                || rule.lore && Hud.lore(s).toLowerCase(Locale.ROOT).contains(want);
    }

    /** RRGGBB, with or without a leading #; -1 when it is not that */
    static int parse(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        if (h.length() != 6) return -1;
        try {
            return Integer.parseInt(h, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = a >>> shift & 255, to = b >>> shift & 255;
            out |= Math.round(from + (to - from) * t) << shift;
        }
        return out;
    }

    static int alpha(int argb, float share) {
        int a = Math.round((argb >>> 24) * Math.max(0, Math.min(1, share)));
        return argb & 0xFFFFFF | a << 24;
    }

    static int rainbow(double hue) {
        return java.awt.Color.HSBtoRGB((float) (hue - Math.floor(hue)), 0.75f, 1f) | 0xFF000000;
    }

    /**
     * The colour of each letter of the name, or null to leave the name as it is. Used for the game's own tooltip text
     * and for the preview.
     */
    public static int[] nameColours(Config.TooltipStyle style, int nameColour, int letters, double seconds) {
        if (style.name == null || style.name == Config.NameLook.PLAIN || letters <= 0) return null;
        double t = seconds * style.speed;
        int first = style.colourFrom == Config.ColourFrom.CUSTOM ? style.colour | 0xFF000000 : nameColour | 0xFF000000;
        int second = (style.colour2 >>> 24) != 0 ? style.colour2 | 0xFF000000 : mix(first, 0xFFFFFFFF, 0.65f);
        int[] out = new int[letters];
        for (int i = 0; i < letters; i++) {
            out[i] = switch (style.name) {
                case GRADIENT -> mix(first, second, (float) (0.5 + 0.5 * Math.sin(i * 0.45 - t * 2.2))) & 0xFFFFFF;
                case RAINBOW -> rainbow(i * 0.06 - t * 0.35) & 0xFFFFFF;
                default -> {
                    // a base that drifts between the two colours, and a white glint running along it now and then
                    int base = mix(first, mix(first, second, 0.55f), (float) (0.5 + 0.5 * Math.sin(i * 0.35 - t * 1.4)));
                    double at = t * 0.45 % 1.0 * (letters + 14) - 4;
                    float glint = (float) Math.max(0, 1 - Math.abs(i - at) / 2.5);
                    yield mix(base, 0xFFFFFFFF, glint) & 0xFFFFFF;
                }
            };
        }
        return out;
    }
}
