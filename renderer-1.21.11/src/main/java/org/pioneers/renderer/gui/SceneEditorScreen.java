package org.pioneers.renderer.gui;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.pioneers.renderer.scene.Param;
import org.pioneers.renderer.scene.Replay;
import org.pioneers.renderer.scene.Scene;
import org.pioneers.renderer.scene.Scenes;
import org.pioneers.renderer.scene.Timeline;

/**
 * The scene editor: a panel down the left side, so that the picture stays in view while it is lit. The scene stays
 * on after the panel is closed. Dragging on the picture looks around.
 */
public final class SceneEditorScreen extends Screen {
    private static final int PANEL = 214, LEFT = 6, WIDE = PANEL - 2 * LEFT, ROW = 19, TOP = 44;
    private static final int[] COLOURS = {0xFFD9A0, 0xFFFFFF, 0xFF9A3C, 0xFF3A30, 0x40FF60, 0x30C8FF, 0x4060FF, 0xB050FF, 0xFF50C0};
    private static final String[] TABS = {"World", "Light", "Picture", "Lamps", "Shots"};

    private static int tab;
    private static int lamp = -1;
    private static int lampPage, keyPage, spotPage;
    private static int key = -1, spot = -1;

    /** Rows of text drawn over the panel, filled in while the widgets are laid out. */
    private final java.util.List<Line> lines = new java.util.ArrayList<>();
    private boolean timelineShown;
    private int builtKeys;

    private record Line(int y, String text, int colour) {
    }

    /** Opens on a tab (0 World to 4 Shots); for the scripted test. */
    public static SceneEditorScreen on(int which) {
        tab = which;
        return new SceneEditorScreen();
    }

    public SceneEditorScreen() {
        super(Component.literal("Scene editor"));
    }

    @Override
    protected void init() {
        lines.clear();
        button(LEFT + WIDE - 44, 4, 44, Scenes.saved().on ? "On" : "Off", () -> {
            Scenes.saved().on = !Scenes.saved().on;
            Scenes.changed();
        });
        int each = WIDE / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int which = i;
            Button b = button(LEFT + i * each, 24, each - 1, TABS[i], () -> tab = which);
            b.active = tab != i;
        }
        int y = TOP;
        switch (tab) {
            case 0 -> y = params(Param.Group.WORLD, y);
            case 1 -> y = params(Param.Group.LIGHT, y);
            case 2 -> y = params(Param.Group.PICTURE, y);
            case 3 -> y = lamps(y);
            default -> y = shots(y);
        }
        timelineShown = Scenes.onTimeline();
        builtKeys = Scenes.saved().timeline.keys.size();
        int bottom = height - ROW - 4;
        button(LEFT, bottom, 70, "Screenshot", Scenes::screenshot);
        button(LEFT + 72, bottom, 62, "Clear", Scenes::reset);
        button(LEFT + 136, bottom, WIDE - 136, "Close", this::onClose);
    }

    private Button button(int x, int y, int w, String label, Runnable press) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> {
            press.run();
            if (minecraft.screen == this) rebuildWidgets();
        }).bounds(x, y, w, ROW - 1).build());
    }

    private int params(Param.Group group, int y) {
        for (Param param : Param.values()) {
            if (param.group != group) continue;
            addRenderableWidget(new ParamSlider(LEFT, y, WIDE - 20, param));
            button(LEFT + WIDE - 19, y, 19, "x", () -> {
                Scenes.edit().values.remove(param.name());
                Scenes.changed();
            });
            y += ROW;
        }
        return y;
    }

    private int lamps(int y) {
        button(LEFT, y, WIDE / 2 - 1, "Add here", () -> add(minecraft.gameRenderer.getMainCamera().position()));
        button(LEFT + WIDE / 2 + 1, y, WIDE / 2 - 1, "Add where I look", () -> {
            HitResult hit = minecraft.player.pick(96, 1, false);
            if (hit.getType() == HitResult.Type.MISS) return;
            // a little back towards the eye, so it sits in front of what was hit
            Vec3 eye = minecraft.gameRenderer.getMainCamera().position();
            add(hit.getLocation().add(eye.subtract(hit.getLocation()).normalize().scale(0.6)));
        });
        y += ROW + 2;
        List<Scene.Lamp> list = Scenes.current().lights;
        int per = 3, pages = Math.max(1, (list.size() + per - 1) / per);
        lampPage = Math.min(lampPage, pages - 1);
        for (int i = lampPage * per; i < Math.min(list.size(), (lampPage + 1) * per); i++) {
            Scene.Lamp each = list.get(i);
            Button b = button(LEFT, y, WIDE, String.format("Lamp %d: strength %.0f at %.0f %.0f %.0f",
                    each.id, each.level, each.x, each.y, each.z), () -> lamp = each.id);
            b.active = lamp != each.id;
            y += ROW;
        }
        if (pages > 1) {
            button(LEFT, y, WIDE, "More lamps (" + (lampPage + 1) + "/" + pages + ")", () -> lampPage = (lampPage + 1) % pages);
            y += ROW;
        }
        if (Scenes.current().light(lamp) == null && !list.isEmpty()) lamp = list.get(0).id;
        Scene.Lamp chosen = Scenes.current().light(lamp);
        if (chosen == null) {
            lines.add(new Line(y + 4, list.isEmpty() ? "No lamps yet." : "Pick a lamp to change it.", 0xFFAAAAAA));
            return y + ROW;
        }
        y += 3;
        addRenderableWidget(new Slider(LEFT, y, WIDE, "Strength", 0, 23, 1, chosen.level, v -> Math.round(v) + "",
                v -> change(l -> l.level = v)));
        y += ROW;
        String[] names = {"Red", "Green", "Blue"};
        for (int c = 0; c < 3; c++) {
            int shift = 16 - 8 * c;
            addRenderableWidget(new Slider(LEFT, y, WIDE, names[c], 0, 255, 1, chosen.color >> shift & 0xFF,
                    v -> Math.round(v) + "", v -> change(l -> l.color = l.color & ~(0xFF << shift) | Math.round(v) << shift)));
            y += ROW;
        }
        int swatch = WIDE / COLOURS.length;
        for (int i = 0; i < COLOURS.length; i++) {
            int colour = COLOURS[i];
            button(LEFT + i * swatch, y, swatch - 1, "", () -> change(l -> l.color = colour));
            lines.add(new Line(-(y * 1000 + i), "", 0xFF000000 | colour));
        }
        y += ROW;
        String[] nudges = {"X-", "X+", "Y-", "Y+", "Z-", "Z+"};
        for (int i = 0; i < 6; i++) {
            int axis = i / 2;
            double by = (i % 2 == 0 ? -0.25 : 0.25);
            button(LEFT + i * (WIDE / 6), y, WIDE / 6 - 1, nudges[i], () -> change(l -> {
                if (axis == 0) l.x += by;
                else if (axis == 1) l.y += by;
                else l.z += by;
            }));
        }
        y += ROW;
        button(LEFT, y, WIDE / 2 - 1, "Move to me", () -> {
            Vec3 at = minecraft.gameRenderer.getMainCamera().position();
            change(l -> {
                l.x = at.x;
                l.y = at.y;
                l.z = at.z;
            });
        });
        button(LEFT + WIDE / 2 + 1, y, WIDE / 2 - 1, "Delete lamp", () -> {
            Scenes.edit().lights.removeIf(l -> l.id == lamp);
            Scenes.changed();
            lamp = -1;
        });
        return y + ROW;
    }

    private void add(Vec3 at) {
        Scene scene = Scenes.edit();
        Scene.Lamp added = new Scene.Lamp();
        added.id = scene.freeId();
        // not one a keyframe already uses for another lamp, or the two would be blended into each other
        for (Timeline.Key k : Scenes.saved().timeline.keys) added.id = Math.max(added.id, k.scene.freeId());
        added.x = at.x;
        added.y = at.y;
        added.z = at.z;
        scene.lights.add(added);
        lamp = added.id;
        lampPage = (scene.lights.size() - 1) / 3;
        Scenes.changed();
    }

    private void change(java.util.function.Consumer<Scene.Lamp> what) {
        Scene.Lamp target = Scenes.edit().light(lamp);
        if (target == null) return;
        what.accept(target);
        Scenes.changed();
    }

    private int shots(int y) {
        lines.add(new Line(y + 2, "Spots: a view and its lighting", 0xFFFFFFFF));
        y += 13;
        var spots = Scenes.saved().spots;
        button(LEFT, y, WIDE, "Save this view as a spot", () -> {
            spot = Scenes.saved().spots.size();
            Scenes.saveSpot("Spot " + (spot + 1));
            spotPage = spot / 3;
        });
        y += ROW;
        int per = 3, pages = Math.max(1, (spots.size() + per - 1) / per);
        spotPage = Math.min(spotPage, pages - 1);
        for (int i = spotPage * per; i < Math.min(spots.size(), (spotPage + 1) * per); i++) {
            int which = i;
            var each = spots.get(i);
            button(LEFT, y, WIDE - 20, each.name + String.format(" (%.0f %.0f %.0f)", each.x, each.y, each.z), () -> {
                spot = which;
                Scenes.goTo(each);
            });
            button(LEFT + WIDE - 19, y, 19, "x", () -> {
                Scenes.saved().spots.remove(which);
                Scenes.changed();
            });
            y += ROW;
        }
        if (pages > 1) {
            button(LEFT, y, WIDE, "More spots (" + (spotPage + 1) + "/" + pages + ")", () -> spotPage = (spotPage + 1) % pages);
            y += ROW;
        }
        y += 4;
        if (!Scenes.inReplay()) {
            lines.add(new Line(y, "Changes over time: open a", 0xFFAAAAAA));
            lines.add(new Line(y + 10, "Flashback replay and come here.", 0xFFAAAAAA));
            return y + 22;
        }
        lines.add(new Line(y, "Keyframes in this replay", 0xFFFFFFFF));
        y += 12;
        button(LEFT, y, WIDE, "Keyframe at this moment", () -> {
            Scenes.addKey();
            key = -1;
        });
        y += ROW;
        var keys = Scenes.saved().timeline.keys;
        int keyPages = Math.max(1, (keys.size() + per - 1) / per);
        keyPage = Math.min(keyPage, keyPages - 1);
        for (int i = keyPage * per; i < Math.min(keys.size(), (keyPage + 1) * per); i++) {
            Timeline.Key k = keys.get(i);
            int which = i;
            button(LEFT, y, WIDE - 80, "Go: " + clock(k.tick), () -> {
                key = which;
                Replay.jumpTo(k.tick);
            });
            button(LEFT + WIDE - 79, y, 59, k.blend ? "Blend" : "Hold", () -> {
                k.blend = !k.blend;
                Scenes.changed();
            });
            button(LEFT + WIDE - 19, y, 19, "x", () -> Scenes.removeKey(k));
            y += ROW;
        }
        if (keyPages > 1) {
            button(LEFT, y, WIDE, "More keyframes (" + (keyPage + 1) + "/" + keyPages + ")",
                    () -> keyPage = (keyPage + 1) % keyPages);
            y += ROW;
        }
        return y;
    }

    /** A replay tick as minutes, seconds and ticks. */
    private static String clock(double tick) {
        int t = (int) Math.round(tick);
        return String.format("%d:%02d.%02d", t / 1200, t / 20 % 60, t % 20);
    }

    @Override
    public void tick() {
        // a jump in the replay, or a keyframe taking over, changes what the panel should show
        if (timelineShown != Scenes.onTimeline() || builtKeys != Scenes.saved().timeline.keys.size()) rebuildWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // no blur and no darkening: the picture is what is being worked on
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, PANEL, height, 0xB0101418);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, LEFT, 9, 0xFFFFFFFF);
        for (Line line : lines) {
            if (line.y() < 0) {
                // a colour swatch over its button
                int packed = -line.y(), y = packed / 1000, i = packed % 1000, swatch = WIDE / COLOURS.length;
                graphics.fill(LEFT + i * swatch + 3, y + 3, LEFT + (i + 1) * swatch - 4, y + ROW - 4, line.colour());
            } else {
                graphics.drawString(font, line.text(), LEFT, line.y(), line.colour());
            }
        }
        if (Scenes.onTimeline()) {
            String at = "At " + clock(Scenes.tick()) + (Scenes.hasDraft() ? ", not kept yet" : "");
            graphics.drawString(font, at, LEFT, height - ROW - 16, Scenes.hasDraft() ? 0xFFFFC040 : 0xFFAAAAAA);
        }
        if (tab == 3) marks(graphics);
    }

    /** Numbers where the lamps are, as far as they are in view. */
    private void marks(GuiGraphics graphics) {
        var camera = minecraft.gameRenderer.getMainCamera();
        for (Scene.Lamp each : Scenes.current().lights) {
            Vec3 at = camera.position();
            Vector3f v = new Vector3f((float) (each.x - at.x), (float) (each.y - at.y), (float) (each.z - at.z));
            camera.rotation().conjugate(new org.joml.Quaternionf()).transform(v);
            if (v.z > -0.1f) continue;
            double half = Math.tan(Math.toRadians(Scenes.fov() > 0 ? Scenes.fov() : minecraft.options.fov().get()) / 2);
            int x = (int) (width / 2.0 + v.x / -v.z / half * height / 2);
            int y = (int) (height / 2.0 - v.y / -v.z / half * height / 2);
            if (x < PANEL || x > width || y < 0 || y > height) continue;
            graphics.fill(x - 5, y - 5, x + 6, y + 6, each.id == lamp ? 0xFFFFFFFF : 0xFF000000);
            graphics.fill(x - 4, y - 4, x + 5, y + 5, 0xFF000000 | each.color);
            graphics.drawString(font, Integer.toString(each.id), x + 8, y - 4, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (event.x() > PANEL && getFocused() == null) {
            minecraft.player.turn(dragX * 4, dragY * 4);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.x() > PANEL) {
            setFocused(null);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Scenes.save();
        minecraft.setScreen(null);
    }

    /** A slider over a range of numbers, snapped to steps. */
    private static class Slider extends AbstractSliderButton {
        private final String label;
        private final float min, max, step;
        private final java.util.function.Function<Float, String> format;
        private final java.util.function.Consumer<Float> set;

        Slider(int x, int y, int w, String label, float min, float max, float step, float now,
               java.util.function.Function<Float, String> format, java.util.function.Consumer<Float> set) {
            super(x, y, w, ROW - 1, Component.empty(), Math.max(0, Math.min(1, (now - min) / (max - min))));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.format = format;
            this.set = set;
            updateMessage();
        }

        float number() {
            return Math.round((min + (float) value * (max - min)) / step) * step;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + format.apply(number())));
        }

        @Override
        protected void applyValue() {
            set.accept(number());
        }
    }

    /** One scene value; greyed wording while the scene leaves it to the game. */
    private static final class ParamSlider extends Slider {
        private final Param param;

        ParamSlider(int x, int y, int w, Param param) {
            super(x, y, w, param.label, param.min, param.max, param.step, shown(param), param::format, v -> {
                Scenes.edit().values.put(param.name(), param.clamp(v));
                Scenes.changed();
            });
            this.param = param;
            updateMessage();
        }

        private static float shown(Param param) {
            Float set = Scenes.current().values.get(param.name());
            return set != null ? set : Scenes.game(param);
        }

        @Override
        protected void updateMessage() {
            // the super constructor asks before this object is whole
            if (param == null) return;
            boolean set = Scenes.current().values.containsKey(param.name());
            setMessage(Component.literal(param.label + ": " + param.format(number()))
                    .withColor(set ? 0xFFFFE080 : 0xFFB0B0B0));
        }
    }
}
