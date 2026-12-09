package org.pioneers.utility.core;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

/** Styles of their own for certain items, names or name colours. */
public final class RulesView<T extends Config.Rule> extends UiView {
    private static final int ROW = 20, TOP = 40, MOST = 64;
    private static final String[] COLOURS = {"FFFFFF", "FFFF55", "55FFFF", "FF55FF", "FFAA00", "FF5555", "55FF55", "5555FF"};
    private static final String[] RARITIES = {"common", "uncommon", "rare", "epic", "gold", "red", "green", "blue"};

    private final Game game;
    private final String title;
    private final Supplier<List<T>> rules;
    private final Supplier<T> create;
    private final Function<T, Object> style;
    private final Entry entry = new Entry();
    private int scroll;
    private float left, panel, height;

    private RulesView(Game game, String title, Supplier<List<T>> rules, Supplier<T> create, Function<T, Object> style) {
        this.game = game;
        this.title = title;
        this.rules = rules;
        this.create = create;
        this.style = style;
    }

    /** new rules start as a copy of the global style */
    public static RulesView<Config.BorderRule> borders(Game game) {
        return new RulesView<>(game, "Border rules", () -> Config.data.borders.rules, () -> {
            Config.BorderRule rule = new Config.BorderRule();
            rule.style = Config.GSON.fromJson(Config.GSON.toJson(Config.data.borders.style), Config.BorderStyle.class);
            return rule;
        }, rule -> rule.style);
    }

    public static RulesView<Config.TooltipRule> tooltips(Game game) {
        return new RulesView<>(game, "Tooltip rules", () -> Config.data.tooltips.rules, () -> {
            Config.TooltipRule rule = new Config.TooltipRule();
            rule.style = Config.GSON.fromJson(Config.GSON.toJson(Config.data.tooltips.style), Config.TooltipStyle.class);
            return rule;
        }, rule -> rule.style);
    }

    private int fitting() {
        return Math.max(1, (int) ((height - TOP - 30) / ROW));
    }

    /** where the text box of a row ends and its other controls begin */
    private float controls() {
        return left + panel - 84;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        height = c.height();
        panel = Math.min(c.width() - 12, 340);
        left = (c.width() - panel) / 2;
        List<T> list = rules.get();
        scroll = Math.max(0, Math.min(scroll, list.size() - fitting()));
        c.fill(left - 6, 6, left + panel + 6, height - 6, 0xE0101218);
        c.text(title, left, 12, 0xFFFFD45A);
        c.text("An item rule beats a group rule, then name rules, then colour rules.", left, 26, 0xFF9A9AA8);
        if (list.isEmpty()) c.text("No rules: every item uses the global style.", left, TOP + 6, 0xFFFFFFFF);
        for (int i = scroll; i < Math.min(list.size(), scroll + fitting()); i++) {
            T rule = list.get(i);
            float y = TOP + (i - scroll) * ROW;
            button(c, left, y, 48, 16, rule.by.name(), mx, my);
            String shown = rule.match.isEmpty() ? hint(rule.by) : rule.match;
            if (rule.by == Config.MatchBy.COLOUR) {
                for (int k = 0; k < COLOURS.length; k++) {
                    if (COLOURS[k].equalsIgnoreCase(rule.match)) shown = rule.match + "  " + RARITIES[k];
                }
            }
            entry.draw(c, rule, shown, left + 52, y + 1, controls() - left - 52 - 22);
            float icon = controls() - 18;
            if (rule.by == Config.MatchBy.COLOUR) {
                int colour = ItemStyles.parse(rule.match.toLowerCase(Locale.ROOT));
                c.fill(icon, y, icon + 16, y + 16, 0xFF000000);
                c.fill(icon + 1, y + 1, icon + 15, y + 15, 0xFF000000 | Math.max(0, colour));
            } else if (rule.by == Config.MatchBy.GROUP) {
                Game.Stack s = ItemGroups.icon(game, ItemGroups.find(rule.match));
                if (!s.empty()) c.item(s.handle(), icon, y, false);
            } else if (rule.by == Config.MatchBy.ITEM && !rule.match.isEmpty()) {
                Game.Stack s = game.stackOf(rule.match.indexOf(':') < 0 ? "minecraft:" + rule.match : rule.match);
                if (!s.empty()) c.item(s.handle(), icon, y, false);
            }
            button(c, controls() + 2, y, 60, 16, "Style...", mx, my);
            button(c, controls() + 66, y, 18, 16, "X", mx, my);
        }
        float y = height - 26, w = (panel - 15) / 6;
        String[] labels = {"+ Held", "+ Item", "+ Group", "+ Name", "+ Colour", "Done"};
        for (int i = 0; i < labels.length; i++) button(c, left + i * (w + 3), y, w, 16, labels[i], mx, my);
    }

    private static String hint(Config.MatchBy by) {
        return switch (by) {
            case ITEM -> "(item id, e.g. minecraft:elytra)";
            case GROUP -> "(click to pick a group)";
            case NAME -> "(part of the name)";
            case COLOUR -> "(colour as RRGGBB)";
        };
    }

    private void add(Config.MatchBy by, String match) {
        List<T> list = rules.get();
        if (list.size() >= MOST) return;
        T rule = create.get();
        rule.by = by;
        rule.match = match;
        list.add(rule);
        scroll = list.size();
        if (match.isEmpty()) edit(rule);
    }

    private void edit(T rule) {
        if (rule.by == Config.MatchBy.GROUP) {
            game.open(new GroupsView(game, name -> rule.match = name));
            return;
        }
        entry.startText(rule, rule.match, typed -> rule.match = typed.trim());
    }

    @Override
    public boolean click(double x, double y, int button) {
        entry.commit();
        List<T> list = rules.get();
        for (int i = scroll; i < Math.min(list.size(), scroll + fitting()); i++) {
            T rule = list.get(i);
            float row = TOP + (i - scroll) * ROW;
            if (!inside(x, y, left, row, panel, 16)) continue;
            if (x < left + 48) {
                Config.MatchBy[] all = Config.MatchBy.values();
                rule.by = all[(rule.by.ordinal() + 1) % all.length];
                rule.match = rule.by == Config.MatchBy.COLOUR ? COLOURS[3]
                        : rule.by == Config.MatchBy.GROUP && !ItemGroups.all().isEmpty() ? ItemGroups.all().get(0).name : "";
            } else if (x >= controls() + 66) {
                list.remove(i);
            } else if (x >= controls() + 2) {
                game.open(new StyleView(game, rule.match.isEmpty() ? title : rule.match, style.apply(rule), rule));
            } else if (x >= controls() - 18 && rule.by == Config.MatchBy.COLOUR) {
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
                    else add(Config.MatchBy.GROUP, "");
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
