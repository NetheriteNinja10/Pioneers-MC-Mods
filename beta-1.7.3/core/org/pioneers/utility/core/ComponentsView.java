package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Edits the data components of the held item as text, with completion for component names, field names and values.
 * What it completes comes from the game: registries, codecs and the items that already have a component.
 */
public final class ComponentsView extends UiView {
    private static final int SIDE = 128, ROW = 11, SUGGESTIONS = 8, TAB = 258, ESCAPE = 256, UP = 265, DOWN = 264,
            ENTER = 257;

    private final Game game;
    private final ComponentsApi api;
    private final TextArea area;
    private final Entry entry = new Entry();
    /** what was changed: new values, and components taken off */
    private final Map<String, String> edits = new LinkedHashMap<>();
    private final Set<String> removed = new LinkedHashSet<>();
    private List<ComponentsApi.Held> held = List.of();
    private String selected = "";
    private boolean adding;
    private String search = "";
    private int listScroll, choice;
    private String status = "";
    private boolean failed;

    private Snbt.Shape shape;
    private String checked, problem;
    private String suggestedFor;
    private List<String> suggestions = List.of();
    private Snbt.Spot spot;
    private boolean dismissed = true;
    private Map<String, List<String>> registries;
    /** for each id, the registries that hold it */
    private Map<String, List<String>> owners;
    private float width, height;

    public ComponentsView(Game game) {
        this.game = game;
        this.api = game.components();
        this.area = new TextArea(game);
        reload();
    }

    private void reload() {
        held = api.held();
        if (selected.isEmpty() && !held.isEmpty()) select(held.get(0).id());
    }

    private String original(String id) {
        for (ComponentsApi.Held h : held) if (h.id().equals(id)) return h.value();
        return null;
    }

    /** keeps what is in the box before showing something else */
    private void keep() {
        if (selected.isEmpty() || removed.contains(selected)) return;
        String now = Snbt.compact(area.text()), was = original(selected);
        if (now.isEmpty() || was != null && now.equals(Snbt.compact(was))) edits.remove(selected);
        else edits.put(selected, now);
    }

    private void select(String id) {
        keep();
        selected = id;
        String value = edits.containsKey(id) ? edits.get(id) : original(id);
        if (value == null) value = api.templates().getOrDefault(id, "");
        if (value.isEmpty() && !api.samples(id).isEmpty()) value = api.samples(id).get(0);
        area.set(Snbt.format(value));
        List<String> samples = new ArrayList<>(api.samples(id));
        samples.add(api.templates().getOrDefault(id, ""));
        samples.add(value);
        shape = Snbt.shape(samples);
        checked = null;
        suggestedFor = null;
        dismissed = true;
        status = "";
    }

    // --- completion

    private void index() {
        if (registries != null) return;
        registries = api.registries();
        owners = new java.util.HashMap<>();
        registries.forEach((name, ids) -> {
            for (String id : ids) owners.computeIfAbsent(id, k -> new ArrayList<>(1)).add(name);
        });
    }

    /** every id of the registries that hold one of the given ids */
    private void sameKind(Iterable<String> seen, Set<String> out) {
        index();
        Set<String> names = new LinkedHashSet<>();
        for (String word : seen) {
            String id = Snbt.bare(word);
            if (id.indexOf(':') < 0) continue;
            List<String> in = owners.get(id);
            // an id in many registries says little about what is wanted here
            if (in != null && in.size() <= 3) names.addAll(in);
        }
        for (String name : names) out.addAll(registries.get(name));
    }

    private void suggest() {
        String text = area.text();
        String state = area.cursor() + ":" + text;
        if (state.equals(suggestedFor)) return;
        suggestedFor = state;
        suggestions = List.of();
        choice = 0;
        if (selected.isEmpty()) return;
        spot = Snbt.spot(text, area.cursor());
        String typed = spot.typed().replace("\"", "").replace("'", "").toLowerCase(Locale.ROOT);
        Set<String> found = new LinkedHashSet<>();
        if (spot.key()) {
            found.addAll(shape.keys.getOrDefault(spot.path(), Set.of()));
            if (spot.path().isEmpty()) found.addAll(api.fields(selected));
            sameKind(new ArrayList<>(found), found);
        } else {
            Set<String> seen = shape.values.getOrDefault(spot.path(), Set.of());
            found.addAll(seen);
            sameKind(seen, found);
            if (seen.stream().anyMatch(v -> v.equals("0b") || v.equals("1b") || v.equals("true") || v.equals("false"))) {
                found.add("true");
                found.add("false");
            }
            // nothing is known about this place: any id the game has, once enough is typed to narrow it
            if (found.isEmpty() && typed.length() >= 3) {
                index();
                found.addAll(owners.keySet());
            }
        }
        List<String> starts = new ArrayList<>(), holds = new ArrayList<>();
        for (String word : found) {
            String plain = Snbt.bare(word).toLowerCase(Locale.ROOT);
            if (plain.equals(typed) && spot.typed().length() > 1) continue;
            int colon = plain.indexOf(':');
            if (plain.startsWith(typed) || colon >= 0 && plain.startsWith(typed, colon + 1)) starts.add(word);
            else if (plain.contains(typed)) holds.add(word);
        }
        starts.sort(null);
        holds.sort(null);
        starts.addAll(holds);
        suggestions = starts.size() > 200 ? starts.subList(0, 200) : starts;
    }

    private void accept() {
        if (choice >= suggestions.size()) return;
        String word = suggestions.get(choice), plain = Snbt.bare(word);
        String out;
        if (spot.key()) {
            out = (plain.matches("[A-Za-z0-9_.+-]+") ? plain : "\"" + plain + "\"") + ": ";
        } else if (plain.indexOf(':') >= 0 && word.equals(plain) && !word.startsWith("{")) {
            out = "\"" + plain + "\"";
        } else {
            out = word;
        }
        area.complete(spot.from(), out);
        dismissed = true;
        suggestedFor = null;
    }

    // --- drawing

    private String shortName(String id) {
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }

    private List<String> listed() {
        if (adding) {
            List<String> out = new ArrayList<>();
            for (String type : api.types()) {
                if (type.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT)) && original(type) == null
                        && !edits.containsKey(type)) out.add(type);
            }
            return out;
        }
        List<String> out = new ArrayList<>();
        for (String id : edits.keySet()) if (original(id) == null) out.add(id);
        for (ComponentsApi.Held h : held) out.add(h.id());
        return out;
    }

    private int rows() {
        return Math.max(1, (int) ((height - 86) / ROW));
    }

    private String fit(Canvas c, String s, float w) {
        while (s.length() > 1 && c.textWidth(s) > w) s = s.substring(1);
        return s;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = c.width();
        height = c.height();
        c.fill(4, 4, width - 4, height - 4, 0xF0101218);
        String item = api.item();
        c.text(item.isEmpty() ? "Hold an item to edit its components" : "Components of " + item, 10, 9, 0xFFFFD45A);
        if (item.isEmpty()) {
            button(c, width - 58, 6, 50, 14, "Close", mx, my);
            return;
        }

        // the list: the stack's components, or every component while one is being added
        button(c, 8, 22, SIDE - 4, 14, adding ? "Back to the item" : "+ Add component", mx, my);
        int y = 40;
        if (adding) {
            c.fill(8, y, SIDE + 4, y + 13, 0xFF202430);
            c.text(fit(c, search.isEmpty() ? "type to search..." : search + "_", SIDE - 10), 11, y + 3,
                    search.isEmpty() ? 0xFF777788 : 0xFFFFFFFF);
            y += 15;
        }
        List<String> list = listed();
        int fit = rows() - (adding ? 2 : 0);
        listScroll = Math.max(0, Math.min(listScroll, list.size() - fit));
        for (int i = listScroll; i < Math.min(list.size(), listScroll + fit); i++, y += ROW) {
            String id = list.get(i);
            boolean hovered = inside(mx, my, 8, y, SIDE - 4, ROW);
            if (!adding && id.equals(selected)) c.fill(8, y, SIDE + 4, y + ROW, 0xFF2E4A78);
            else if (hovered) c.fill(8, y, SIDE + 4, y + ROW, 0xFF272B38);
            int colour = 0xFFE6E6EE;
            if (!adding) {
                if (removed.contains(id)) colour = 0xFFFF6060;
                else if (edits.containsKey(id)) colour = 0xFF8FD98F;
                else {
                    for (ComponentsApi.Held h : held) if (h.id().equals(id) && h.fromItem()) colour = 0xFF9A9AA8;
                }
            } else if (adding && i == listScroll) {
                c.fill(8, y, 10, y + ROW, 0xFFFFD45A);
            }
            c.text(fit(c, shortName(id), SIDE - 10), 11, y + 1, colour);
        }

        float left = SIDE + 10, w = width - left - 8, bottom = height - 40;
        if (selected.isEmpty()) {
            c.text("Choose a component on the left.", left, 40, 0xFF9A9AA8);
        } else {
            c.text(selected + (removed.contains(selected) ? "  (will be removed)" : ""), left, 25, 0xFF7FC4FF);
            area.draw(c, left, 36, w, bottom - 36 - 12);
            String now = Snbt.compact(area.text());
            if (!now.equals(checked)) {
                checked = now;
                problem = now.isEmpty() ? "nothing entered" : api.check(selected, now);
            }
            if (problem == null) c.text("Valid.", left, bottom - 9, 0xFF55FF55);
            else c.text(fit(c, problem, w), left, bottom - 9, 0xFFFF6060);
        }
        if (!status.isEmpty()) c.text(fit(c, status, width - 16), 8, height - 38, failed ? 0xFFFF6060 : 0xFF55FF55);

        float by = height - 24;
        float x = 8;
        for (String label : buttons()) {
            float bw = c.textWidth(label) + 10;
            button(c, x, by, bw, 16, label, mx, my);
            x += bw + 3;
        }
        if (entry.active()) {
            c.fill(left, bottom - 34, left + w, bottom - 13, 0xFF202430);
            c.text("Type text, &6 colours, &l bold, | for a new lore line. Enter to use.", left + 3, bottom - 32, 0xFF9A9AA8);
            entry.draw(c, "text", "", left + 1, bottom - 24, w - 2);
        }
        popup(c);
        buttonWidths = c;
    }

    private Canvas buttonWidths;

    private List<String> buttons() {
        List<String> out = new ArrayList<>(List.of("Format", "One line", "Revert", removed.contains(selected) ? "Keep" : "Remove"));
        if (textual(selected)) out.add("Write text...");
        out.add("Apply");
        out.add("Copy /give");
        out.add("Close");
        return out;
    }

    private static boolean textual(String id) {
        return id.endsWith("custom_name") || id.endsWith("item_name") || id.endsWith("lore");
    }

    private void popup(Canvas c) {
        if (selected.isEmpty() || entry.active() || adding) return;
        suggest();
        if (dismissed || suggestions.isEmpty()) return;
        float[] at = area.caret(c);
        int shown = Math.min(SUGGESTIONS, suggestions.size());
        int first = Math.max(0, Math.min(choice - SUGGESTIONS / 2, suggestions.size() - shown));
        float w = 60;
        for (int i = 0; i < shown; i++) w = Math.max(w, c.textWidth(suggestions.get(first + i)) + 8);
        w = Math.min(w, width - 20);
        float x = Math.max(8, Math.min(at[0], width - w - 8));
        float y = at[1] + 11 + shown * ROW > height - 30 ? at[1] - 3 - shown * ROW : at[1] + 11;
        c.fill(x - 1, y - 1, x + w + 1, y + shown * ROW + 1, 0xFF46506A);
        c.fill(x, y, x + w, y + shown * ROW, 0xFF171A24);
        for (int i = 0; i < shown; i++) {
            if (first + i == choice) c.fill(x, y + i * ROW, x + w, y + (i + 1) * ROW, 0xFF2E4A78);
            c.text(fit(c, suggestions.get(first + i), w - 8), x + 4, y + i * ROW + 1, 0xFFFFFFFF);
        }
    }

    // --- input

    @Override
    public boolean click(double mx, double my, int button) {
        if (api.item().isEmpty()) {
            if (inside(mx, my, width - 58, 6, 50, 14)) game.back();
            return true;
        }
        entry.commit();
        if (inside(mx, my, 8, 22, SIDE - 4, 14)) {
            adding = !adding;
            search = "";
            listScroll = 0;
            return true;
        }
        int y = adding ? 55 : 40;
        if (mx >= 8 && mx < SIDE + 4 && my >= y && my < height - 44) {
            List<String> list = listed();
            int i = listScroll + (int) ((my - y) / ROW);
            if (i < list.size()) pick(list.get(i));
            return true;
        }
        float by = height - 24, x = 8;
        if (my >= by && my < by + 16 && buttonWidths != null) {
            for (String label : buttons()) {
                float bw = buttonWidths.textWidth(label) + 10;
                if (mx >= x && mx < x + bw) {
                    press(label);
                    return true;
                }
                x += bw + 3;
            }
            return true;
        }
        if (!selected.isEmpty() && mx >= SIDE + 10 && my >= 36 && my < height - 52) {
            area.click(mx, my, (game.modifiers() & 1) != 0);
            dismissed = true;
        }
        return true;
    }

    private void pick(String id) {
        if (adding) {
            adding = false;
            listScroll = 0;
            select(id);
            removed.remove(id);
            // a new component counts as an edit even when left as suggested
            edits.put(id, Snbt.compact(area.text()));
        } else {
            select(id);
        }
    }

    private void press(String label) {
        switch (label) {
            case "Format" -> area.change(Snbt.format(area.text()));
            case "One line" -> area.change(Snbt.compact(area.text()));
            case "Revert" -> {
                edits.remove(selected);
                removed.remove(selected);
                String id = selected;
                selected = "";
                if (original(id) != null) select(id);
                else if (!held.isEmpty()) select(held.get(0).id());
            }
            case "Remove" -> {
                if (!selected.isEmpty()) {
                    removed.add(selected);
                    edits.remove(selected);
                }
            }
            case "Keep" -> removed.remove(selected);
            case "Write text..." -> entry.startText("text", "", this::write);
            case "Apply" -> {
                keep();
                for (Map.Entry<String, String> e : edits.entrySet()) {
                    String wrong = api.check(e.getKey(), e.getValue());
                    if (wrong != null) {
                        say(shortName(e.getKey()) + ": " + wrong, true);
                        return;
                    }
                }
                String why = api.apply(edits, new ArrayList<>(removed));
                if (why != null) {
                    say(why, true);
                    return;
                }
                say("Applied to the held item.", false);
                edits.clear();
                removed.clear();
                // the game has the new stack on the next look
                held = api.held();
            }
            case "Copy /give" -> {
                keep();
                game.clipboard(api.command(edits, new ArrayList<>(removed)));
                say("Command copied.", false);
            }
            default -> game.back();
        }
    }

    private void say(String text, boolean wrong) {
        status = text;
        failed = wrong;
    }

    private void write(String typed) {
        if (typed.isBlank()) return;
        String json;
        if (selected.endsWith("lore")) {
            StringBuilder lines = new StringBuilder("[");
            for (String line : typed.split("\\|")) lines.append(lines.length() > 1 ? "," : "").append(json(line));
            json = lines.append(']').toString();
        } else {
            json = json(typed);
        }
        area.change(Snbt.format(api.text(selected, json)));
    }

    /** text with & codes as a JSON text component */
    static String json(String typed) {
        String[] names = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
                "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"};
        List<String> parts = new ArrayList<>();
        StringBuilder run = new StringBuilder();
        String colour = null;
        Set<String> styles = new LinkedHashSet<>();
        for (int i = 0; i <= typed.length(); i++) {
            String nextColour = colour;
            Set<String> nextStyles = new LinkedHashSet<>(styles);
            int skip = 0;
            if (i + 1 < typed.length() && typed.charAt(i) == '&') {
                char code = Character.toLowerCase(typed.charAt(i + 1));
                int index = "0123456789abcdef".indexOf(code);
                String style = code == 'l' ? "bold" : code == 'o' ? "italic" : code == 'n' ? "underlined"
                        : code == 'm' ? "strikethrough" : code == 'k' ? "obfuscated" : null;
                if (index >= 0) {
                    nextColour = names[index];
                    nextStyles.clear();
                    skip = 1;
                } else if (style != null) {
                    nextStyles.add(style);
                    skip = 1;
                } else if (code == 'r') {
                    nextColour = null;
                    nextStyles.clear();
                    skip = 1;
                } else if (code == '#' && i + 7 < typed.length() && typed.substring(i + 2, i + 8).matches("[0-9a-fA-F]{6}")) {
                    nextColour = typed.substring(i + 1, i + 8);
                    nextStyles.clear();
                    skip = 7;
                }
            }
            if ((skip > 0 || i == typed.length()) && run.length() > 0) {
                StringBuilder part = new StringBuilder("{\"text\":\"").append(run.toString().replace("\\", "\\\\").replace("\"", "\\\""))
                        .append('"');
                if (colour != null) part.append(",\"color\":\"").append(colour).append('"');
                // names and lore are slanted by the game unless told otherwise
                if (!styles.contains("italic")) part.append(",\"italic\":false");
                for (String style : styles) part.append(",\"").append(style).append("\":true");
                parts.add(part.append('}').toString());
                run.setLength(0);
            }
            colour = nextColour;
            styles = nextStyles;
            if (skip > 0) i += skip;
            else if (i < typed.length()) run.append(typed.charAt(i));
        }
        if (parts.isEmpty()) return "{\"text\":\"\"}";
        if (parts.size() == 1) return parts.get(0);
        return "{\"text\":\"\",\"italic\":false,\"extra\":[" + String.join(",", parts) + "]}";
    }

    @Override
    public void scroll(double mx, double my, double amount) {
        if (mx < SIDE + 6) listScroll = Math.max(0, listScroll - (int) Math.signum(amount) * 3);
        else if (!dismissed && suggestions.size() > 1) choice = Math.floorMod(choice - (int) Math.signum(amount), suggestions.size());
        else area.scroll(amount);
    }

    @Override
    public void typed(char ch) {
        if (entry.active()) {
            entry.typed(ch);
        } else if (adding) {
            if (ch > 32 && ch < 127 && search.length() < 60) {
                search += ch;
                listScroll = 0;
            }
        } else if (!selected.isEmpty()) {
            area.typed(ch);
            dismissed = false;
        }
    }

    @Override
    public boolean paste(String text) {
        if (entry.active() || adding || selected.isEmpty()) return false;
        area.paste(text.replace("\r", ""));
        dismissed = true;
        return true;
    }

    @Override
    public void key(int code) {
        if (entry.active()) {
            entry.key(code);
            return;
        }
        if (adding) {
            if (code == ESCAPE) adding = false;
            else if (code == 259 && !search.isEmpty()) search = search.substring(0, search.length() - 1);
            else if (code == TAB || code == ENTER) {
                List<String> list = listed();
                if (!list.isEmpty()) pick(list.get(Math.min(listScroll, list.size() - 1)));
            } else if (code == DOWN) listScroll++;
            else if (code == UP) listScroll--;
            return;
        }
        boolean open = !dismissed && !suggestions.isEmpty();
        if (code == ESCAPE) {
            if (open) dismissed = true;
            else game.back();
        } else if (code == TAB) {
            if (open) accept();
            else {
                dismissed = false;
                suggestedFor = null;
            }
        } else if (open && (code == UP || code == DOWN)) {
            choice = Math.floorMod(choice + (code == UP ? -1 : 1), suggestions.size());
        } else if (!selected.isEmpty()) {
            boolean used = area.key(code);
            if (used && code != 259) dismissed = true;
        }
    }

    @Override
    public boolean typing() {
        return true;
    }

    @Override
    public void closed() {
        entry.commit();
    }
}
