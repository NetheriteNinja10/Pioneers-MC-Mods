package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;

/** The options of one border or tooltip style on the left, and what it looks like on the right. */
public final class StyleView extends UiView {
    private final Game game;
    private final String title;
    private final Object style;
    private final Config.Rule rule;
    private final OptionList list = new OptionList();
    private float panel, height;

    /** rule: the rule the style belongs to, or null for the global style */
    public StyleView(Game game, String title, Object style, Config.Rule rule) {
        this.game = game;
        this.title = title;
        this.style = style;
        this.rule = rule;
        bind();
    }

    private void bind() {
        List<OptionList.Action> actions = new ArrayList<>();
        if (style instanceof Config.TooltipStyle t) {
            actions.add(new OptionList.Action(t.picture.isEmpty() ? "Choose a background picture..." : "Picture: " + t.picture,
                    () -> game.open(new FilesView(game, "Tooltip picture", "tooltips", false, () -> t.picture, name -> {
                        t.picture = name;
                        t.background = Config.TooltipBackground.PICTURE;
                        ImageStore.clear();
                    }))));
        }
        list.bind(style, this::hidden, actions);
    }

    /** options that mean nothing with the others as they are */
    private boolean hidden(String field) {
        if (style instanceof Config.BorderStyle b) {
            return field.equals("colour") && b.colourFrom != Config.ColourFrom.CUSTOM
                    || field.equals("colour2") && b.colourFrom == Config.ColourFrom.RAINBOW;
        }
        Config.TooltipStyle t = (Config.TooltipStyle) style;
        boolean picture = t.background == Config.TooltipBackground.PICTURE;
        return (field.equals("fit") || field.equals("dim")) && !picture
                || field.equals("colour") && t.colourFrom != Config.ColourFrom.CUSTOM
                || field.equals("colour2") && t.colourFrom == Config.ColourFrom.RAINBOW
                || field.equals("amount") && t.effect == Config.TooltipEffect.NONE;
    }

    /** an item to show the style on; one this rule would match when it belongs to a rule */
    private Game.Stack sample(String id, String name, int colour) {
        Game.Stack s = game.stackOf(id);
        if (s.empty()) return new Game.Stack(null, id, name, 1, 0, 0, colour);
        return s;
    }

    private Game.Stack sample() {
        Game.Stack held = game.mainHand();
        if (rule != null && rule.by == Config.MatchBy.ITEM) {
            String id = rule.match.indexOf(':') < 0 ? "minecraft:" + rule.match : rule.match;
            return sample(id, id, 0xFF55FF);
        }
        if (rule != null && rule.by == Config.MatchBy.GROUP && !ItemStyles.matches(rule, held)) {
            Game.Stack first = ItemGroups.icon(game, ItemGroups.find(rule.match));
            if (!first.empty()) return first;
        }
        Game.Stack s = held.empty() ? sample("minecraft:diamond_sword", "Diamond Sword", 0x55FFFF) : held;
        if (rule == null || ItemStyles.matches(rule, s)) return s;
        if (rule.by == Config.MatchBy.NAME) {
            return new Game.Stack(s.handle(), s.id(), rule.match.isBlank() ? s.name() : rule.match, 1, 0, 0, s.colour());
        }
        int colour = ItemStyles.parse(rule.match);
        return new Game.Stack(s.handle(), s.id(), s.name(), 1, 0, 0, colour < 0 ? s.colour() : colour);
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        height = c.height();
        panel = Math.min(250, c.width() * 0.56f);
        bind();
        c.fill(4, 4, 4 + panel, height - 4, 0xE0101218);
        c.text(title, 10, 10, 0xFFFFD45A);
        list.render(c, 8, 24, panel - 8, height - 24, mx, my);
        button(c, 8, height - 20, panel - 8, 14, "Done", mx, my);

        float left = 4 + panel, middle = (left + c.width()) / 2;
        double seconds = System.currentTimeMillis() % 3_600_000 / 1000.0;
        if (style instanceof Config.BorderStyle b) borders(c, b, middle, seconds);
        else tooltip(c, (Config.TooltipStyle) style, left, middle, seconds);
    }

    private void slot(Canvas c, Config.BorderStyle st, Game.Stack s, float x, float y, float scale, double seconds) {
        c.push(x, y, scale);
        c.fill(-1, -1, 17, 17, 0xFF8B8B8B);
        c.fill(-1, -1, 16, 0, 0xFF373737);
        c.fill(-1, 0, 0, 16, 0xFF373737);
        boolean plain = !st.white && st.colourFrom == Config.ColourFrom.ITEM_NAME && (s.colour() & 0xFFFFFF) == 0xFFFFFF;
        if (st.show && !plain) BorderArt.draw(c, st, s.colour(), 0, 0, seconds);
        if (!s.empty()) c.item(s.handle(), 0, 0, false);
        c.pop();
    }

    private void borders(Canvas c, Config.BorderStyle st, float middle, double seconds) {
        float y = height / 2 - 40;
        if (rule != null) {
            slot(c, st, sample(), middle - 32, y, 4, seconds);
            return;
        }
        // names in each of the usual colours
        Game.Stack[] samples = {sample("minecraft:dirt", "Dirt", 0xFFFFFF), sample("minecraft:nether_star", "Nether Star", 0xFFFF55),
                sample("minecraft:golden_apple", "Golden Apple", 0x55FFFF), sample("minecraft:dragon_egg", "Dragon Egg", 0xFF55FF)};
        for (int i = 0; i < samples.length; i++) {
            slot(c, st, samples[i], middle - 38 + (i % 2) * 42, y + (i / 2) * 42, 2, seconds);
        }
    }

    private void tooltip(Canvas c, Config.TooltipStyle st, float left, float middle, double seconds) {
        Game.Stack s = sample();
        String name = s.name();
        List<String> lines = new ArrayList<>();
        lines.add(name);
        if (!st.subtitle.isBlank()) lines.add(st.subtitle);
        lines.add("A line of the item's text");
        lines.add("and another one");
        float w = 0;
        for (String line : lines) w = Math.max(w, c.textWidth(line));
        float h = lines.size() * 10 + 2;
        float x = Math.max(left + 32, middle - w / 2), y = Math.max(62, height / 2 - h / 2);
        if (!st.show) {
            c.fill(x - 4, y - 4, x + w + 4, y + h + 4, 0xF0100010);
        } else {
            TooltipArt.draw(c, st, s, x, y, w, h, seconds);
        }
        int[] colours = st.show ? ItemStyles.nameColours(st, s.colour(), name.length(), seconds) : null;
        if (colours == null) {
            c.text(name, x, y, 0xFF000000 | s.colour());
        } else {
            float at = x;
            for (int i = 0; i < name.length(); i++) {
                String letter = name.substring(i, i + 1);
                c.text(letter, at, y, 0xFF000000 | colours[i]);
                at += c.textWidth(letter);
            }
        }
        for (int i = 1; i < lines.size(); i++) {
            boolean subtitle = i == 1 && !st.subtitle.isBlank();
            c.text(lines.get(i), x, y + 2 + i * 10, subtitle ? 0xFFB9A6D6 : 0xFFA8A8A8);
        }
    }

    @Override
    public boolean click(double x, double y, int button) {
        if (inside(x, y, 8, height - 20, panel - 8, 14)) {
            list.commit();
            game.back();
            return true;
        }
        return list.click(x, y, button);
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        list.drag(x);
    }

    @Override
    public void release(double x, double y) {
        list.release();
    }

    @Override
    public void scroll(double x, double y, double amount) {
        list.scroll(amount);
    }

    @Override
    public void typed(char ch) {
        list.typed(ch);
    }

    @Override
    public void key(int code) {
        list.key(code);
    }

    @Override
    public boolean typing() {
        return list.typing();
    }

    @Override
    public void closed() {
        list.commit();
        Config.save();
    }
}
