package org.pioneers.utility.core;

import java.util.ArrayList;
import java.util.List;

/** Edits the particle effects of one trigger: the effects on the left, the chosen one's settings on the right. */
public final class ParticleView extends UiView {
    private static final int SIDE = 112, TOP = 26, LINE = 13;
    private final Game game;
    private final Config.Trigger trigger;
    private final OptionList list = new OptionList();
    private Config.Emitter selected;
    /** the particle search text, or null when not searching */
    private String query;
    private int listScroll;
    private float left, width, height;

    public ParticleView(Game game, Config.Trigger trigger) {
        this.game = game;
        this.trigger = trigger;
        List<Config.Emitter> mine = mine();
        select(mine.isEmpty() ? null : mine.get(0));
    }

    private List<Config.Emitter> mine() {
        return Config.data.particles.stream().filter(e -> e.trigger == trigger).toList();
    }

    private void select(Config.Emitter e) {
        selected = e;
        query = null;
        boolean hit = trigger == Config.Trigger.HIT;
        list.bind(e, name -> hit ? name.equals("every") : name.equals("repeats") || name.equals("delay"), List.of());
    }

    private void add(Config.Emitter e) {
        e.trigger = trigger;
        Config.data.particles.add(e);
        select(e);
        listScroll = Math.max(0, mine().size() - shownRows());
    }

    private int shownRows() {
        return Math.max(1, (int) ((height - TOP - 44) / LINE));
    }

    private static String shortName(String id) {
        return id.replace("minecraft:", "");
    }

    private List<String> matches() {
        List<String> found = new ArrayList<>();
        for (String id : game.particleIds()) {
            if (id.contains(query)) found.add(id);
        }
        found.sort(null);
        return found;
    }

    private int searchScroll;

    private int searchRows() {
        return Math.max(1, (int) ((height - TOP - 22) / LINE));
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        width = Math.min(c.width() - 12, 440);
        left = (c.width() - width) / 2;
        height = c.height() - 12;
        c.fill(left - 4, 4, left + width + 4, height + 8, 0xD0101218);
        c.text(trigger == Config.Trigger.HIT ? "Hit particles" : "Velocity particles", left + 2, 11, 0xFFFFD45A);

        List<Config.Emitter> mine = mine();
        int rows = shownRows();
        for (int i = 0; i < rows && i + listScroll < mine.size(); i++) {
            Config.Emitter e = mine.get(i + listScroll);
            float y = TOP + i * LINE;
            c.fill(left, y, left + SIDE, y + LINE - 1, e == selected ? 0xFF46506A : inside(mx, my, left, y, SIDE, LINE) ? 0x60FFFFFF : 0x18FFFFFF);
            String name = (i + listScroll + 1) + ". " + shortName(e.particle);
            while (name.length() > 4 && c.textWidth(name) > SIDE - 18) name = name.substring(0, name.length() - 1);
            ParticleIcons.draw(c, game, e.particle, left + 2, y + 1, 10, e.colour);
            c.text(name, left + 15, y + 2, e.enabled ? 0xFFFFFFFF : 0xFF808080);
        }
        float half = (SIDE - 2) / 2f;
        button(c, left, height - 28, half, 14, "Add", mx, my);
        button(c, left + half + 2, height - 28, half, 14, "Copy", mx, my);
        button(c, left, height - 12, half, 14, "Delete", mx, my);
        button(c, left + half + 2, height - 12, half, 14, "Try it", mx, my);

        float rx = left + SIDE + 6, rw = width - SIDE - 6;
        if (selected == null) {
            c.text("No effects yet: press Add.", rx + 4, TOP + 5, 0xFF9AA4B8);
            return;
        }
        if (query != null) {
            c.fill(rx, TOP, rx + rw, TOP + 16, 0xFF202430);
            c.text(query.isEmpty() ? "type to search particles (Esc to go back)" : query + "_", rx + 4, TOP + 4,
                    query.isEmpty() ? 0xFF808080 : 0xFFFFFFFF);
            List<String> found = matches();
            for (int i = 0; i < searchRows() && i + searchScroll < found.size(); i++) {
                float y = TOP + 20 + i * LINE;
                c.fill(rx, y, rx + rw, y + LINE - 1, inside(mx, my, rx, y, rw, LINE) ? 0xFF46506A : 0xFF282C38);
                ParticleIcons.draw(c, game, found.get(i + searchScroll), rx + 3, y + 1, 10, selected.colour);
                c.text(shortName(found.get(i + searchScroll)), rx + 17, y + 2, 0xFFFFFFFF);
            }
            return;
        }
        button(c, rx, TOP, rw, 16, "Particle: " + shortName(selected.particle) + "  (click to change)", mx, my);
        ParticleIcons.draw(c, game, selected.particle, rx + 3, TOP + 2, 12, selected.colour);
        list.render(c, rx, TOP + 20, rw, height + 4, mx, my);
    }

    @Override
    public boolean click(double mx, double my, int button) {
        float half = (SIDE - 2) / 2f;
        if (inside(mx, my, left, height - 28, half, 14)) {
            list.commit();
            Config.Emitter e = new Config.Emitter();
            if (trigger == Config.Trigger.VELOCITY) {
                e.minSpeed = 0.5f;
                e.count = 6;
                e.shape = Config.Shape.TRAIL;
                e.motion = Config.Motion.NONE;
            }
            add(e);
            return true;
        }
        if (inside(mx, my, left + half + 2, height - 28, half, 14)) {
            list.commit();
            if (selected != null) add(selected.copy());
            return true;
        }
        if (inside(mx, my, left, height - 12, half, 14)) {
            if (selected != null) {
                int at = mine().indexOf(selected);
                Config.data.particles.remove(selected);
                List<Config.Emitter> rest = mine();
                select(rest.isEmpty() ? null : rest.get(Math.min(at, rest.size() - 1)));
                listScroll = Math.max(0, Math.min(listScroll, rest.size() - shownRows()));
            }
            return true;
        }
        if (inside(mx, my, left + half + 2, height - 12, half, 14)) {
            list.commit();
            if (selected != null) game.preview(selected);
            return true;
        }
        List<Config.Emitter> mine = mine();
        for (int i = 0; i < shownRows() && i + listScroll < mine.size(); i++) {
            if (inside(mx, my, left, TOP + i * LINE, SIDE, LINE)) {
                list.commit();
                select(mine.get(i + listScroll));
                return true;
            }
        }
        if (selected == null) return false;
        float rx = left + SIDE + 6, rw = width - SIDE - 6;
        if (query != null) {
            List<String> found = matches();
            for (int i = 0; i < searchRows() && i + searchScroll < found.size(); i++) {
                if (inside(mx, my, rx, TOP + 20 + i * LINE, rw, LINE)) {
                    selected.particle = found.get(i + searchScroll);
                    query = null;
                    return true;
                }
            }
            return true;
        }
        if (inside(mx, my, rx, TOP, rw, 16)) {
            list.commit();
            query = "";
            searchScroll = 0;
            return true;
        }
        return list.click(mx, my, button);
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
        int step = (int) Math.signum(amount);
        if (x < left + SIDE) listScroll = Math.max(0, Math.min(Math.max(0, mine().size() - shownRows()), listScroll - step));
        else if (query != null) searchScroll = Math.max(0, Math.min(Math.max(0, matches().size() - searchRows()), searchScroll - step * 3));
        else list.scroll(amount);
    }

    @Override
    public void typed(char ch) {
        if (query == null) {
            list.typed(ch);
        } else if (Character.isLetterOrDigit(ch) || ch == '_' || ch == ' ') {
            query += ch == ' ' ? '_' : Character.toLowerCase(ch);
            searchScroll = 0;
        }
    }

    @Override
    public void key(int code) {
        if (query == null) {
            list.key(code);
        } else if (code == 256) {
            query = null;
        } else if (code == 259 && !query.isEmpty()) {
            query = query.substring(0, query.length() - 1);
        }
    }

    @Override
    public boolean typing() {
        return query != null || list.typing();
    }

    @Override
    public void closed() {
        list.commit();
        super.closed();
    }
}
