package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Picks the items of one group: search, click items, or add everything found at once. */
public final class GroupItemsView extends UiView {
    private static final int CELL = 18;

    private final Game game;
    private final Config.ItemGroup group;
    private final List<String> all = new ArrayList<>();
    private List<String> shown = new ArrayList<>();
    private final List<Object[]> chips = new ArrayList<>();
    private String query = "";
    private String status = "";
    private int scrollRows, count = -1;
    private float left, panel, top, height;
    private int cols = 1, fitting = 1;

    public GroupItemsView(Game game, Config.ItemGroup group) {
        this.game = game;
        this.group = group;
        // the game's own order, with its own items before the ones other mods add
        for (String id : game.itemIds()) if (id.startsWith("minecraft:")) all.add(id);
        for (String id : game.itemIds()) if (!id.startsWith("minecraft:")) all.add(id);
        refilter();
    }

    private void refilter() {
        shown = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (String id : all) {
            if (q.isEmpty() || (q.indexOf('*') >= 0 ? ItemGroups.matches(q, id) : id.contains(q))) shown.add(id);
        }
        scrollRows = 0;
    }

    private int members() {
        if (count < 0) {
            count = 0;
            for (String id : all) if (ItemGroups.contains(group, id)) count++;
        }
        return count;
    }

    /** adds an id or pattern; false when the group already has it or is full */
    private boolean add(String entry) {
        String e = ItemGroups.normal(entry);
        if (e.isEmpty() || group.items.size() >= ItemGroups.MOST_ENTRIES) return false;
        if (e.indexOf('*') >= 0 ? group.items.contains(e) : ItemGroups.contains(group, e)) return false;
        group.items.add(e);
        count = -1;
        return true;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        height = c.height();
        panel = Math.min(c.width() - 12, 400);
        left = (c.width() - panel) / 2;
        c.fill(left - 6, 6, left + panel + 6, height - 6, 0xE8101218);
        c.text("Items of " + group.name, left, 12, 0xFFFFD45A);
        c.fill(left, 24, left + panel, 38, 0xFF202430);
        c.text(query.isEmpty() ? "type to search, or a pattern such as *_sword" : query + "_", left + 4, 28,
                query.isEmpty() ? 0xFF808080 : 0xFFFFFFFF);
        float w3 = (panel - 6) / 3, w4 = (panel - 9) / 4;
        String[] first = {"Add all shown (" + shown.size() + ")", "Remove all shown", "Add as a pattern"};
        for (int i = 0; i < 3; i++) button(c, left + i * (w3 + 3), 42, w3, 14, first[i], mx, my);
        String[] second = {"Held item", "Everything I carry", "Clear group", "Done"};
        for (int i = 0; i < 4; i++) button(c, left + i * (w4 + 3), 58, w4, 14, second[i], mx, my);

        // patterns, each removed by a click
        chips.clear();
        float x = left, y = 76;
        for (String entry : group.items) {
            if (entry.indexOf('*') < 0) continue;
            String label = entry + " x";
            float w = c.textWidth(label) + 8;
            if (x + w > left + panel) {
                x = left;
                y += 12;
                if (y > 100) break;
            }
            c.fill(x, y, x + w, y + 11, 0xFF2A5A9A);
            c.text(label, x + 4, y + 2, 0xFFFFFFFF);
            chips.add(new Object[] {x, y, w, entry});
            x += w + 3;
        }
        top = Math.max(90, chips.isEmpty() ? 78 : y + 14);
        String line = members() + " items in this group" + (status.isEmpty() ? "" : "  -  " + status);
        c.text(line, left, top, 0xFF9A9AA8);
        top += 12;

        cols = Math.max(1, (int) (panel / CELL));
        fitting = Math.max(1, (int) ((height - 24 - top) / CELL));
        int rows = (shown.size() + cols - 1) / cols;
        scrollRows = Math.max(0, Math.min(scrollRows, rows - fitting));
        String hover = null;
        for (int r = 0; r < fitting; r++) {
            for (int k = 0; k < cols; k++) {
                int idx = (scrollRows + r) * cols + k;
                if (idx >= shown.size()) break;
                String id = shown.get(idx);
                float cx = left + k * CELL, cy = top + r * CELL;
                boolean over = inside(mx, my, cx, cy, CELL, CELL);
                int back = group.items.contains(id) ? 0xE0308040 : ItemGroups.contains(group, id) ? 0xE02A5A9A : 0x80303440;
                c.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, over ? 0xFF6A7490 : back);
                Game.Stack s = game.stackOf(id);
                if (!s.empty()) c.item(s.handle(), cx + 1, cy + 1, false);
                if (over) hover = id;
            }
        }
        if (shown.isEmpty()) c.text("No items match", left, top + 4, 0xFFFFFFFF);
        if (hover != null) {
            String how = group.items.contains(hover) ? "  (in the group, click to take out)"
                    : ItemGroups.contains(group, hover) ? "  (in through " + ItemGroups.pattern(group, hover) + ")" : "  (click to add)";
            c.text(game.stackOf(hover).name() + "  " + hover + how, left, height - 18, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean click(double mx, double my, int button) {
        float w3 = (panel - 6) / 3, w4 = (panel - 9) / 4;
        for (int i = 0; i < 3; i++) {
            if (!inside(mx, my, left + i * (w3 + 3), 42, w3, 14)) continue;
            int changed = 0;
            if (i == 0) {
                for (String id : shown) if (add(id)) changed++;
                status = "added " + changed;
            } else if (i == 1) {
                for (String id : shown) if (group.items.remove(id)) changed++;
                count = -1;
                status = changed + " taken out" + (changed == 0 ? " (items added by a pattern stay until it is removed)" : "");
            } else if (query.isBlank()) {
                status = "type something to search first";
            } else {
                String pattern = query.indexOf('*') >= 0 ? query : "*" + query + "*";
                status = add(pattern) ? "pattern " + pattern + " added" : "already there";
            }
            return true;
        }
        for (int i = 0; i < 4; i++) {
            if (!inside(mx, my, left + i * (w4 + 3), 58, w4, 14)) continue;
            switch (i) {
                case 0 -> {
                    Game.Stack held = game.mainHand();
                    status = !held.empty() && add(held.id()) ? held.name() + " added" : "nothing new in your hand";
                }
                case 1 -> {
                    int added = 0;
                    for (Game.Stack s : game.carried()) if (!s.empty() && add(s.id())) added++;
                    status = "added " + added;
                }
                case 2 -> {
                    group.items.clear();
                    count = -1;
                    status = "cleared";
                }
                default -> game.back();
            }
            return true;
        }
        for (Object[] chip : chips) {
            if (inside(mx, my, (float) chip[0], (float) chip[1], (float) chip[2], 11)) {
                group.items.remove((String) chip[3]);
                count = -1;
                return true;
            }
        }
        for (int r = 0; r < fitting; r++) {
            for (int k = 0; k < cols; k++) {
                int idx = (scrollRows + r) * cols + k;
                if (idx >= shown.size() || !inside(mx, my, left + k * CELL, top + r * CELL, CELL, CELL)) continue;
                String id = shown.get(idx);
                if (group.items.remove(id)) {
                    count = -1;
                    status = "";
                } else if (ItemGroups.contains(group, id)) {
                    status = "in through " + ItemGroups.pattern(group, id) + "; remove that pattern above";
                } else {
                    add(id);
                    status = "";
                }
                return true;
            }
        }
        return true;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        scrollRows = Math.max(0, scrollRows - (int) Math.signum(amount) * 2);
    }

    @Override
    public void typed(char ch) {
        if (Character.isLetterOrDigit(ch) || ch == '_' || ch == ':' || ch == '*') query += Character.toLowerCase(ch);
        else if (ch == ' ') query += '_';
        else return;
        refilter();
    }

    @Override
    public void key(int code) {
        if (code == 259 && !query.isEmpty()) {
            query = query.substring(0, query.length() - 1);
            refilter();
        }
    }
}
