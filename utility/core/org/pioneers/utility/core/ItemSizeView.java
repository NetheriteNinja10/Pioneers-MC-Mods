package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Type to search an item, click it to add it, then change its size. */
public final class ItemSizeView extends UiView {
    private final Game game;
    private String query = "";
    private float scroll;
    private float left;
    private final Entry entry = new Entry();

    public ItemSizeView(Game game) {
        this.game = game;
    }

    private List<String> matches() {
        List<String> found = new ArrayList<>();
        if (query.isEmpty()) return found;
        for (String id : game.itemIds()) {
            if (id.contains(query)) found.add(id);
        }
        found.sort((a, b) -> a.length() != b.length() ? a.length() - b.length() : a.compareTo(b));
        return found.size() > 8 ? found.subList(0, 8) : found;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        left = c.width() / 2f - 150;
        c.fill(left - 6, 6, left + 306, c.height() - 6, 0xD0101218);
        c.text("Item sizes - type to search, click to add, Esc to go back", left, 12, 0xFFFFD45A);
        c.fill(left, 24, left + 300, 40, 0xFF202430);
        c.text(query.isEmpty() ? "search item id..." : query + "_", left + 4, 28, query.isEmpty() ? 0xFF808080 : 0xFFFFFFFF);
        button(c, left, 44, 145, 14, "Add held item", mx, my);
        button(c, left + 155, 44, 145, 14, "Add a group of items...", mx, my);
        float y = 62;
        for (String id : matches()) {
            c.fill(left, y, left + 300, y + 17, inside(mx, my, left, y, 300, 17) ? 0xFF46506A : 0xFF282C38);
            c.item(game.stackOf(id).handle(), left + 1, y, false);
            c.text(id, left + 22, y + 5, 0xFFFFFFFF);
            y += 18;
        }
        if (!query.isEmpty()) return;
        y -= scroll;
        for (Map.Entry<String, Float> e : Config.data.view.sizes.entrySet()) {
            if (y >= 60 && y + 20 < c.height() - 8) {
                boolean group = e.getKey().startsWith(ItemGroups.KEY);
                Game.Stack icon = group ? ItemGroups.icon(game, ItemGroups.find(e.getKey().substring(1))) : game.stackOf(e.getKey());
                if (!icon.empty()) c.item(icon.handle(), left, y + 1, false);
                c.text(group ? "Group: " + e.getKey().substring(1) : e.getKey().replace("minecraft:", ""), left + 20, y + 5,
                        group ? 0xFF8FD0FF : 0xFFFFFFFF);
                button(c, left + 190, y, 16, 16, "-", mx, my);
                entry.draw(c, e.getKey(), String.format("%.2f", e.getValue()), left + 209, y + 1, 38);
                button(c, left + 250, y, 16, 16, "+", mx, my);
                button(c, left + 274, y, 26, 16, "del", mx, my);
            }
            y += 20;
        }
    }

    @Override
    public boolean click(double mx, double my, int button) {
        Map<String, Float> sizes = Config.data.view.sizes;
        entry.commit();
        if (inside(mx, my, left, 44, 145, 14)) {
            Game.Stack held = game.mainHand();
            if (!held.empty()) sizes.putIfAbsent(held.id(), 1f);
            query = "";
            return true;
        }
        if (inside(mx, my, left + 155, 44, 145, 14)) {
            game.open(new GroupsView(game, name -> sizes.putIfAbsent(ItemGroups.KEY + name, 1f)));
            return true;
        }
        float y = 62;
        for (String id : matches()) {
            if (inside(mx, my, left, y, 300, 17)) {
                sizes.putIfAbsent(id, 1f);
                query = "";
                return true;
            }
            y += 18;
        }
        if (!query.isEmpty()) return false;
        y -= scroll;
        for (String id : List.copyOf(sizes.keySet())) {
            if (y >= 60) {
                if (inside(mx, my, left + 190, y, 16, 16)) sizes.put(id, Math.max(0.1f, sizes.get(id) - 0.1f));
                else if (inside(mx, my, left + 250, y, 16, 16)) sizes.put(id, Math.max(sizes.get(id), Math.min(4f, sizes.get(id) + 0.1f)));
                else if (inside(mx, my, left + 274, y, 26, 16)) sizes.remove(id);
                else if (inside(mx, my, left + 209, y, 38, 16)) {
                    entry.start(id, String.format("%.2f", sizes.get(id)), text -> {
                        Float v = Entry.number(text, 0.1f, 100);
                        if (v != null) sizes.put(id, v);
                    });
                }
            }
            y += 20;
        }
        return true;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        scroll = (float) Math.clamp(scroll - amount * 20, 0, Math.max(0, Config.data.view.sizes.size() * 20 - 100));
    }

    @Override
    public void typed(char ch) {
        if (entry.active()) {
            entry.typed(ch);
            return;
        }
        if (Character.isLetterOrDigit(ch) || ch == '_' || ch == ':') query += Character.toLowerCase(ch);
        else if (ch == ' ') query += '_';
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

    @Override
    public void key(int code) {
        if (entry.active()) {
            entry.key(code);
            return;
        }
        if (code == 259 && !query.isEmpty()) query = query.substring(0, query.length() - 1);
    }
}
