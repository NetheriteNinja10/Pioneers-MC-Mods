package org.pioneers.utility.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The item groups: a name and a set of items each. From here a group gets its own border, tooltip or size in one go.
 * With pick set it is a list to choose a group from.
 */
public final class GroupsView extends UiView {
    private static final int ROW = 22, TOP = 40;

    private final Game game;
    private final Consumer<String> pick;
    private final Entry entry = new Entry();
    private final Map<Config.ItemGroup, int[]> counts = new HashMap<>();
    private Config.ItemGroup sure;
    private String status = "";
    private int scroll;
    private float left, panel, height;

    public GroupsView(Game game) {
        this(game, null);
    }

    /** pick is told the name of the group chosen; null for the full editor */
    public GroupsView(Game game, Consumer<String> pick) {
        this.game = game;
        this.pick = pick;
    }

    private int fitting() {
        return Math.max(1, (int) ((height - TOP - 36) / ROW));
    }

    /** how wide the buttons at the right of a row are, with the gaps */
    private float buttons() {
        return pick != null ? 38 + 3 + 34 : 38 + 3 + 40 + 3 + 44 + 3 + 30 + 3 + (trims() ? 32 + 3 : 0) + 18;
    }

    private boolean trims() {
        return game.drawsTrimColours() && (Sync.granted() || Sync.auraGranted());
    }

    private int count(Config.ItemGroup g) {
        int sig = g.items.hashCode();
        int[] known = counts.get(g);
        if (known == null || known[0] != sig) {
            int n = 0;
            for (String id : game.itemIds()) if (ItemGroups.contains(g, id)) n++;
            known = new int[] {sig, n};
            counts.put(g, known);
        }
        return known[1];
    }

    private static boolean styled(Config.ItemGroup g, boolean tooltip) {
        for (Config.ItemRule r : Config.data.rules) {
            if (r.by == Config.MatchBy.GROUP && g.name.equalsIgnoreCase(r.match)) return (tooltip ? r.tooltip : r.border) != null;
        }
        return false;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        height = c.height();
        panel = Math.min(c.width() - 12, 400);
        left = (c.width() - panel) / 2;
        List<Config.ItemGroup> list = ItemGroups.all();
        scroll = Math.max(0, Math.min(scroll, list.size() - fitting()));
        c.fill(left - 6, 6, left + panel + 6, height - 6, 0xE8101218);
        c.text(pick != null ? "Pick a group" : "Item groups", left, 12, 0xFFFFD45A);
        c.text(pick != null ? "Click Use on the group to take." : "Give a group a border, tooltip or size and every item in it gets it.",
                left, 26, 0xFF9A9AA8);
        if (list.isEmpty()) c.text("No groups yet. Make one with + New group.", left, TOP + 6, 0xFFFFFFFF);
        float right = left + panel;
        for (int i = scroll; i < Math.min(list.size(), scroll + fitting()); i++) {
            Config.ItemGroup g = list.get(i);
            float y = TOP + (i - scroll) * ROW;
            float x = right - buttons();
            float nameWidth = x - 3 - 66 - left;
            entry.draw(c, g, g.name.isEmpty() ? "(name)" : g.name, left, y + 1, nameWidth);
            Game.Stack icon = ItemGroups.icon(game, g);
            if (!icon.empty()) c.item(icon.handle(), left + nameWidth + 4, y, false);
            c.text(count(g) + " items", left + nameWidth + 24, y + 5, 0xFFC8C8D0);
            if (pick != null) {
                button(c, x, y, 38, 16, "Items", mx, my);
                button(c, x + 41, y, 34, 16, "Use", mx, my);
                continue;
            }
            button(c, x, y, 38, 16, "Items", mx, my);
            x += 41;
            button(c, x, y, 40, 16, "Border", mx, my);
            if (styled(g, false)) c.fill(x + 36, y + 1, x + 39, y + 4, 0xFF55FF55);
            x += 43;
            button(c, x, y, 44, 16, "Tooltip", mx, my);
            if (styled(g, true)) c.fill(x + 40, y + 1, x + 43, y + 4, 0xFF55FF55);
            x += 47;
            button(c, x, y, 30, 16, "Size", mx, my);
            if (Config.data.view.sizes.containsKey(ItemGroups.KEY + g.name)) c.fill(x + 26, y + 1, x + 29, y + 4, 0xFF55FF55);
            x += 33;
            if (trims()) {
                button(c, x, y, 32, 16, "Trim", mx, my);
                if (g.trim.enabled && Sync.granted() || g.trim.aura && Sync.auraGranted()) c.fill(x + 28, y + 1, x + 31, y + 4, 0xFF55FF55);
                x += 35;
            }
            button(c, x, y, 18, 16, g == sure ? "!" : "X", mx, my);
        }
        if (!status.isEmpty()) c.text(status, left, height - 36, 0xFFFFAA55);
        float w = (panel - 3) / 2, y = height - 22;
        button(c, left, y, w, 16, "+ New group", mx, my);
        button(c, left + w + 3, y, w, 16, "Done", mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        entry.commit();
        List<Config.ItemGroup> list = ItemGroups.all();
        float right = left + panel;
        for (int i = scroll; i < Math.min(list.size(), scroll + fitting()); i++) {
            Config.ItemGroup g = list.get(i);
            float y = TOP + (i - scroll) * ROW;
            if (my < y || my >= y + 16) continue;
            float x = right - buttons();
            if (mx < x) {
                if (mx < x - 66 - 3) {
                    sure = null;
                    entry.startText(g, g.name, text -> status = ItemGroups.rename(g, text) ? "" : "that name is empty or taken");
                }
                return true;
            }
            if (mx < x + 38) {
                game.open(new GroupItemsView(game, g));
            } else if (pick != null) {
                if (mx >= x + 41 && mx < x + 75) {
                    pick.accept(g.name);
                    game.back();
                }
            } else if (mx >= x + 41 && mx < x + 81) {
                Config.ItemRule rule = ItemGroups.borderRule(g);
                game.open(new StyleView(game, g.name, rule.border, rule));
            } else if (mx >= x + 84 && mx < x + 128) {
                Config.ItemRule rule = ItemGroups.tooltipRule(g);
                game.open(new StyleView(game, g.name, rule.tooltip, rule));
            } else if (mx >= x + 131 && mx < x + 161) {
                Config.data.view.sizes.putIfAbsent(ItemGroups.KEY + g.name, 1f);
                game.open(new ItemSizeView(game));
            } else if (trims() && mx >= x + 164 && mx < x + 196) {
                game.open(new TrimView(game, g.name, g.trim));
            } else if (mx >= x + 164 + (trims() ? 35 : 0)) {
                if (g == sure) {
                    ItemGroups.delete(g);
                    sure = null;
                    status = "";
                } else {
                    sure = g;
                    status = "Click ! again to delete \"" + g.name + "\" and what was set for it";
                }
                return true;
            }
            sure = null;
            status = "";
            return true;
        }
        float w = (panel - 3) / 2, y = height - 22;
        if (inside(mx, my, left, y, w, 16)) {
            Config.ItemGroup g = ItemGroups.create("");
            if (g == null) {
                status = "that is the most groups";
            } else {
                scroll = list.size();
                entry.startText(g, g.name, text -> status = ItemGroups.rename(g, text) ? "" : "that name is empty or taken");
            }
        } else if (inside(mx, my, left + w + 3, y, w, 16)) {
            game.back();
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
        super.closed();
    }
}
