package org.pioneers.utility.core;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Borders and tooltips of their own for certain items, names or name colours, in order of priority. */
public final class RulesView extends UiView {
    private static final int ROW = 20, TOP = 50, MOST = 64;
    private static final String[] COLOURS = {"FFFFFF", "FFFF55", "55FFFF", "FF55FF", "FFAA00", "FF5555", "55FF55", "5555FF"};
    private static final String[] RARITIES = {"common", "uncommon", "rare", "epic", "gold", "red", "green", "blue"};

    private final Game game;
    private final Entry entry = new Entry();
    private int scroll;
    private float left, panel, height;

    public RulesView(Game game) {
        this.game = game;
    }

    private static List<Config.ItemRule> rules() {
        return Config.data.rules;
    }

    private int fitting() {
        return Math.max(1, (int) ((height - TOP - 30) / ROW));
    }

    private static boolean named(Config.ItemRule rule) {
        return rule.by == Config.MatchBy.NAME || rule.by == Config.MatchBy.NAME_IN_GROUP;
    }

    private static boolean pictured(Config.ItemRule rule) {
        return !named(rule);
    }

    /** where the Tooltip, Border and remove buttons begin */
    private float looks() {
        return left + panel - 100;
    }

    /** the width of a row's text box */
    private float box(Config.ItemRule rule) {
        float taken = 90 + (named(rule) ? 30 : 0) + (rule.by == Config.MatchBy.NAME_IN_GROUP ? 62 : 0)
                + (pictured(rule) ? 20 : 0);
        return looks() - left - taken - 2;
    }

    private static String label(Config.MatchBy by) {
        return by == Config.MatchBy.NAME_IN_GROUP ? "NAME+GRP" : by.name();
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        height = c.height();
        panel = Math.min(c.width() - 12, 390);
        left = (c.width() - panel) / 2;
        List<Config.ItemRule> list = rules();
        scroll = Math.max(0, Math.min(scroll, list.size() - fitting()));
        c.fill(left - 6, 6, left + panel + 6, height - 6, 0xE0101218);
        c.text("Border and tooltip rules", left, 12, 0xFFFFD45A);
        c.text("The higher rule wins; move rules with the arrows.", left, 24, 0xFF9A9AA8);
        c.text("Right-click Tooltip or Border to take that look off a rule.", left, 35, 0xFF9A9AA8);
        if (list.isEmpty()) c.text("No rules: every item uses the global styles.", left, TOP + 6, 0xFFFFFFFF);
        for (int i = scroll; i < Math.min(list.size(), scroll + fitting()); i++) {
            Config.ItemRule rule = list.get(i);
            float y = TOP + (i - scroll) * ROW;
            button(c, left, y, 11, 16, "^", mx, my);
            button(c, left + 12, y, 11, 16, "v", mx, my);
            button(c, left + 25, y, 62, 16, label(rule.by), mx, my);
            float x = left + 90, w = box(rule);
            String shown = rule.match.isEmpty() ? hint(rule.by) : rule.match;
            if (rule.by == Config.MatchBy.COLOUR) {
                for (int k = 0; k < COLOURS.length; k++) {
                    if (COLOURS[k].equalsIgnoreCase(rule.match)) shown = rule.match + "  " + RARITIES[k];
                }
            }
            entry.draw(c, rule, shown, x, y + 1, w);
            x += w + 2;
            if (named(rule)) {
                button(c, x, y, 28, 16, "Lore", mx, my);
                if (rule.lore) c.fill(x + 23, y + 2, x + 26, y + 5, 0xFF55FF55);
                x += 30;
            }
            if (rule.by == Config.MatchBy.NAME_IN_GROUP) {
                String group = rule.group.isEmpty() ? "group..." : rule.group;
                while (group.length() > 1 && c.textWidth(group) > 56) group = group.substring(0, group.length() - 1);
                button(c, x, y, 60, 16, group, mx, my);
            }
            if (rule.by == Config.MatchBy.COLOUR) {
                int colour = ItemStyles.parse(rule.match.toLowerCase(Locale.ROOT));
                c.fill(x, y, x + 16, y + 16, 0xFF000000);
                c.fill(x + 1, y + 1, x + 15, y + 15, 0xFF000000 | Math.max(0, colour));
            } else if (rule.by == Config.MatchBy.GROUP) {
                Game.Stack s = ItemGroups.icon(game, ItemGroups.find(rule.match));
                if (!s.empty()) c.item(s.handle(), x, y, false);
            } else if (rule.by == Config.MatchBy.ITEM && !rule.match.isEmpty()) {
                Game.Stack s = game.stackOf(rule.match.indexOf(':') < 0 ? "minecraft:" + rule.match : rule.match);
                if (!s.empty()) c.item(s.handle(), x, y, false);
            }
            x = looks();
            button(c, x, y, 42, 16, "Tooltip", mx, my);
            if (rule.tooltip != null) c.fill(x + 38, y + 1, x + 41, y + 4, 0xFF55FF55);
            button(c, x + 44, y, 38, 16, "Border", mx, my);
            if (rule.border != null) c.fill(x + 78, y + 1, x + 81, y + 4, 0xFF55FF55);
            button(c, x + 84, y, 16, 16, "X", mx, my);
        }
        float y = height - 26, w = (panel - 15) / 6;
        String[] labels = {"+ Held", "+ Item", "+ Group", "+ Name", "+ Colour", "Done"};
        for (int i = 0; i < labels.length; i++) button(c, left + i * (w + 3), y, w, 16, labels[i], mx, my);
    }

    private static String hint(Config.MatchBy by) {
        return switch (by) {
            case ITEM -> "(item id, e.g. elytra)";
            case GROUP -> "(click to pick a group)";
            case NAME, NAME_IN_GROUP -> "(part of the name)";
            case COLOUR -> "(colour as RRGGBB)";
        };
    }

    private void add(Config.MatchBy by, String match) {
        List<Config.ItemRule> list = rules();
        if (list.size() >= MOST) return;
        Config.ItemRule rule = new Config.ItemRule();
        rule.by = by;
        rule.match = match;
        list.add(0, rule); // a new rule starts on top, where it takes effect
        scroll = 0;
        if (match.isEmpty()) edit(rule);
    }

    private void edit(Config.ItemRule rule) {
        if (rule.by == Config.MatchBy.GROUP) {
            game.open(new GroupsView(game, name -> rule.match = name));
            return;
        }
        entry.startText(rule, rule.match, typed -> rule.match = typed.trim());
    }

    private void style(Config.ItemRule rule, boolean tooltip, boolean remove) {
        if (remove) {
            if (tooltip) rule.tooltip = null;
            else rule.border = null;
            return;
        }
        // a new look starts as a copy of the global one
        if (tooltip && rule.tooltip == null) {
            rule.tooltip = Config.GSON.fromJson(Config.GSON.toJson(Config.data.tooltips.style), Config.TooltipStyle.class);
        }
        if (!tooltip && rule.border == null) {
            rule.border = Config.GSON.fromJson(Config.GSON.toJson(Config.data.borders.style), Config.BorderStyle.class);
        }
        String name = rule.match.isEmpty() ? "Rule" : rule.match;
        game.open(new StyleView(game, name, tooltip ? rule.tooltip : rule.border, rule));
    }

    @Override
    public boolean click(double x, double y, int button) {
        entry.commit();
        List<Config.ItemRule> list = rules();
        for (int i = scroll; i < Math.min(list.size(), scroll + fitting()); i++) {
            Config.ItemRule rule = list.get(i);
            float row = TOP + (i - scroll) * ROW;
            if (!inside(x, y, left, row, panel, 16)) continue;
            float text = left + 90, after = text + box(rule) + 2;
            if (x < left + 12) {
                if (i > 0) Collections.swap(list, i, i - 1);
            } else if (x < left + 24) {
                if (i < list.size() - 1) Collections.swap(list, i, i + 1);
            } else if (x < left + 88) {
                Config.MatchBy[] all = Config.MatchBy.values();
                Config.MatchBy next = all[(rule.by.ordinal() + 1) % all.length];
                // the two name kinds follow each other, so a typed name survives the step between them
                boolean keep = named(rule) && next == Config.MatchBy.NAME_IN_GROUP;
                rule.by = next;
                if (!keep) {
                    rule.match = next == Config.MatchBy.COLOUR ? COLOURS[3]
                            : next == Config.MatchBy.GROUP && !ItemGroups.all().isEmpty() ? ItemGroups.all().get(0).name : "";
                }

                if (next == Config.MatchBy.NAME_IN_GROUP && rule.group.isEmpty() && !ItemGroups.all().isEmpty()) {
                    rule.group = ItemGroups.all().get(0).name;
                }
            } else if (x >= looks() + 84) {
                list.remove(i);
            } else if (x >= looks() + 44) {
                style(rule, false, button == 1);
            } else if (x >= looks()) {
                style(rule, true, button == 1);
            } else if (x < after) {
                edit(rule);
            } else if (named(rule) && x < after + 30) {
                rule.lore = !rule.lore;
            } else if (rule.by == Config.MatchBy.NAME_IN_GROUP) {
                game.open(new GroupsView(game, name -> rule.group = name));
            } else if (rule.by == Config.MatchBy.COLOUR) {
                int next = 0;
                for (int k = 0; k < COLOURS.length; k++) {
                    if (COLOURS[k].equalsIgnoreCase(rule.match)) next = (k + 1) % COLOURS.length;
                }
                rule.match = COLOURS[next];
            } else {
                edit(rule);
            }
            return true;
        }
        float row = height - 26, w = (panel - 15) / 6;
        for (int i = 0; i < 6; i++) {
            if (!inside(x, y, left + i * (w + 3), row, w, 16)) continue;
            switch (i) {
                case 0 -> {
                    Game.Stack held = game.mainHand();
                    if (!held.empty()) add(Config.MatchBy.ITEM, held.id());
                }
                case 1 -> add(Config.MatchBy.ITEM, "");
                case 2 -> {
                    if (ItemGroups.all().isEmpty()) game.open(new GroupsView(game));
                    else add(Config.MatchBy.GROUP, ItemGroups.all().get(0).name);
                }
                case 3 -> add(Config.MatchBy.NAME, "");
                case 4 -> add(Config.MatchBy.COLOUR, COLOURS[3]);
                default -> game.back();
            }
        }
        return true;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        scroll = Math.max(0, scroll - (int) Math.signum(amount));
    }

    @Override
    public void typed(char ch) {
        entry.typed(ch);
    }

    @Override
    public void key(int code) {
        entry.key(code);
    }

    @Override
    public boolean typing() {
        return entry.active();
    }

    @Override
    public void closed() {
        entry.commit();
        Config.save();
    }
}
