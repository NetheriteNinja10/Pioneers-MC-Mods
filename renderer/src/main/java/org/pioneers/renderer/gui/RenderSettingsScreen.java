package org.pioneers.renderer.gui;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.pioneers.renderer.RenderConfig;

/** Quality preset and one switch per feature. Changes apply at once and are saved when the screen closes. */
public final class RenderSettingsScreen extends Screen {
    private final Screen parent;

    public RenderSettingsScreen(Screen parent) {
        super(Component.literal("Pioneers Renderer"));
        this.parent = parent;
    }

    private static Component label(String name, boolean on) {
        return Component.literal(name + ": " + (on ? "On" : "Off"));
    }

    /** Compact on small windows so all nine rows and Done fit. */
    private boolean compact() {
        return height < 300;
    }

    private int top() {
        return compact() ? 28 : height / 6;
    }

    private int rowHeight() {
        return compact() ? 18 : 20;
    }

    private int rowY(int row) {
        return top() + (compact() ? 24 + row * 20 : 30 + row * 24);
    }

    private static Component pixelLabel(int pixels) {
        return Component.literal("Shadow pixels: " + (pixels == 0 ? "Smooth" : pixels + " per block"));
    }

    private void toggle(int column, int row, String name, BooleanSupplier get, Consumer<Boolean> set) {
        int x = width / 2 - 154 + column * 158, y = rowY(row);
        addRenderableWidget(Button.builder(label(name, get.getAsBoolean()), button -> {
            set.accept(!get.getAsBoolean());
            button.setMessage(label(name, get.getAsBoolean()));
        }).bounds(x, y, 150, rowHeight()).build());
    }

    private void slider(int column, int row, String name, float max, Supplier<Float> get, Consumer<Float> set) {
        int x = width / 2 - 154 + column * 158, y = rowY(row);
        addRenderableWidget(new AbstractSliderButton(x, y, 150, rowHeight(),
                Component.literal(name + ": " + Math.round(get.get() * 100) + "%"), get.get() / max) {
            @Override
            protected void updateMessage() {
                setMessage(Component.literal(name + ": " + Math.round(value * max * 100) + "%"));
            }

            @Override
            protected void applyValue() {
                set.accept((float) (value * max));
            }
        });
    }

    @Override
    protected void init() {
        RenderConfig.Data d = RenderConfig.settings;
        addRenderableWidget(Button.builder(Component.literal("Quality preset: " + d.preset), button -> {
            RenderConfig.Preset[] all = RenderConfig.Preset.values();
            RenderConfig.Preset current = RenderConfig.Preset.valueOf(d.preset);
            RenderConfig.apply(all[(current.ordinal() + 1) % all.length]);
            rebuildWidgets();
        }).bounds(width / 2 - 154, top(), 308, rowHeight()).build());
        toggle(0, 0, "Sky light", () -> d.skyLight, v -> d.skyLight = v);
        toggle(1, 0, "Sun and moon shadows", () -> d.shadows, v -> d.shadows = v);
        toggle(0, 1, "Entity shadows", () -> d.entityShadows, v -> d.entityShadows = v);
        toggle(1, 1, "Water", () -> d.water, v -> d.water = v);
        toggle(0, 2, "Bloom", () -> d.bloom, v -> d.bloom = v);
        toggle(1, 2, "God rays", () -> d.godRays, v -> d.godRays = v);
        toggle(0, 3, "Lens flare", () -> d.lensFlare, v -> d.lensFlare = v);
        toggle(1, 3, "Haze", () -> d.fog, v -> d.fog = v);
        toggle(0, 4, "Tone mapping and grading", () -> d.grading, v -> d.grading = v);
        addRenderableWidget(Button.builder(Component.literal("Light colours..."),
                button -> minecraft.setScreen(new LightEditorScreen(this))).bounds(width / 2 - 154 + 158, rowY(4), 150, rowHeight()).build());
        toggle(0, 5, "Armor trim glow", () -> d.trimGlow, v -> d.trimGlow = v);
        addRenderableWidget(Button.builder(pixelLabel(d.shadowPixels), button -> {
            int[] steps = {0, 2, 4, 8, 16};
            int next = 0;
            for (int i = 0; i < steps.length; i++) if (steps[i] == d.shadowPixels) next = (i + 1) % steps.length;
            d.shadowPixels = steps[next];
            button.setMessage(pixelLabel(d.shadowPixels));
        }).bounds(width / 2 - 154 + 158, rowY(5), 150, rowHeight()).build());
        slider(0, 6, "Water strength", 1f, () -> d.waterStrength, v -> d.waterStrength = v);
        slider(1, 6, "Trim glow", 1f, () -> d.trimGlowStrength, v -> d.trimGlowStrength = v);
        slider(0, 7, "Shadow darkness", 1f, () -> d.shadowStrength, v -> d.shadowStrength = v);
        slider(1, 7, "Bloom", 1f, () -> d.bloomStrength, v -> d.bloomStrength = v);
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 - 100, rowY(8), 200, rowHeight()).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (org.pioneers.renderer.PioneersRenderer.legacyScreens) graphics.fill(0, 0, width, height, 0x80000000);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, compact() ? 12 : 20, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        RenderConfig.save();
        minecraft.setScreen(parent);
    }
}
