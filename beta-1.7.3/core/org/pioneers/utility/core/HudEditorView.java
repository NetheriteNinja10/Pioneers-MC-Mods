package org.pioneers.utility.core;

/** Drag HUD elements around; scroll over one to scale it, or middle click to type its scale. */
public final class HudEditorView extends UiView {
    private final Entry entry = new Entry();
    private Hud.Element held, boxed;
    private float grabX, grabY, boxX, boxY;
    private Canvas canvas;

    @Override
    public boolean transparent() {
        return true;
    }

    @Override
    public void render(Canvas c, int mx, int my) {
        canvas = c;
        String help = "Drag to move, scroll or middle click to resize, R resets all, Esc saves";
        c.text(help, (c.width() - c.textWidth(help)) / 2f, c.height() * 0.78f, 0xFFFFD45A);
        for (Hud.Element e : Hud.elements()) {
            float[] box = Hud.box(c, e, e.measure(c, true));
            boolean hover = inside(mx, my, box[0], box[1], box[2], box[3]);
            c.fill(box[0] - 1, box[1] - 1, box[0] + box[2] + 1, box[1] + box[3] + 1,
                    e == held || hover ? 0x6055AAFF : 0x30FFFFFF);
            Hud.draw(c, e, true);
            if (hover) c.text(e.title(), mx + 8, my - 8, 0xFFFFFFFF);
        }
        if (entry.active()) {
            c.fill(boxX - 2, boxY - 13, boxX + 92, boxY + 15, 0xF0101218);
            c.text("Scale of " + boxed.title(), boxX, boxY - 10, 0xFFFFD45A);
            entry.draw(c, "scale", "", boxX, boxY, 90);
        }
    }

    private Hud.Element at(double mx, double my) {
        if (canvas == null) return null;
        var elements = Hud.elements();
        for (int i = elements.size() - 1; i >= 0; i--) {
            Hud.Element e = elements.get(i);
            float[] box = Hud.box(canvas, e, e.measure(canvas, true));
            if (inside(mx, my, box[0], box[1], Math.max(box[2], 8), Math.max(box[3], 8))) {
                grabX = (float) mx - box[0];
                grabY = (float) my - box[1];
                return e;
            }
        }
        return null;
    }

    @Override
    public boolean click(double x, double y, int button) {
        entry.commit();
        Hud.Element e = at(x, y);
        if (button == 2) {
            if (e == null) return false;
            boxed = e;
            boxX = Math.clamp((float) x, 4, canvas.width() - 96);
            boxY = Math.clamp((float) y, 16, canvas.height() - 18);
            entry.start("scale", String.format("%.2f", e.place().scale), text -> {
                Float v = Entry.number(text, 0.1f, 40);
                if (v != null) e.place().scale = v;
            });
            return true;
        }
        held = e;
        return held != null;
    }

    @Override
    public void drag(double x, double y, double dx, double dy) {
        if (held == null) return;
        float[] box = Hud.box(canvas, held, held.measure(canvas, true));
        Config.Place p = held.place();
        float freeW = canvas.width() - box[2], freeH = canvas.height() - box[3];
        if (freeW > 0) p.x = Math.clamp(((float) x - grabX) / freeW, 0, 1);
        if (freeH > 0) p.y = Math.clamp(((float) y - grabY) / freeH, 0, 1);
    }

    @Override
    public void release(double x, double y) {
        held = null;
    }

    @Override
    public void scroll(double x, double y, double amount) {
        Hud.Element e = at(x, y);
        if (e == null) return;
        float now = e.place().scale;
        // a typed scale past the scrolling range stays until scrolled back towards it
        e.place().scale = Math.clamp(now + (float) amount * 0.1f, Math.min(now, 0.5f), Math.max(now, 3));
    }

    @Override
    public void typed(char ch) {
        entry.typed(ch);
    }

    @Override
    public boolean typing() {
        return entry.active();
    }

    @Override
    public void key(int code) {
        if (entry.active()) entry.key(code);
        else if (code == 'R') Config.data.hud.clear();
    }

    @Override
    public void closed() {
        entry.commit();
        super.closed();
    }
}
