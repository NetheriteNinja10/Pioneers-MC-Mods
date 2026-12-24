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
    /** 0: the main switches; 1: finer settings and the extra effects. */
    private int page;

    public RenderSettingsScreen(Screen parent) {
        super(Component.literal("Pioneers Renderer"));
        this.parent = parent;
    }

    /** For the autotest: open on the second page. */
    public void showMorePage() {
        page = 1;
    }

    public void showSkyPage() {
        page = 2;
    }

    public void showScalePage() {
        page = 3;
    }

    private static Component label(String name, boolean on) {
        return Component.literal(name + ": " + (on ? "On" : "Off"));
    }

    /** Compact on small windows so all ten rows and Done fit. */
    private boolean compact() {
        return height < 330;
    }

    private int top() {
        return compact() ? 26 : height / 6;
    }

    private int rowHeight() {
        return compact() ? 18 : 20;
    }

    private int rowY(int row) {
        return top() + (compact() ? 22 + row * 19 : 30 + row * 24);
    }

    private static Component pixelLabel(String name, int pixels) {
        return Component.literal(name + ": " + (pixels == 0 ? "soft" : pixels + "px"));
    }

    /** A half width button that steps through the texel sizes. */
    private void pixels(int x, int y, String name, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
        addRenderableWidget(Button.builder(pixelLabel(name, get.getAsInt()), button -> {
            int[] steps = {0, 2, 4, 8, 16, 32};
            int next = 0;
            for (int i = 0; i < steps.length; i++) if (steps[i] == get.getAsInt()) next = (i + 1) % steps.length;
            set.accept(steps[next]);
            button.setMessage(pixelLabel(name, get.getAsInt()));
        }).bounds(x, y, 74, rowHeight()).build());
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

    /** A whole number setting between min and max. */
    private void intSlider(int column, int row, String name, int min, int max, String unit, Supplier<Integer> get, Consumer<Integer> set) {
        int x = width / 2 - 154 + column * 158, y = rowY(row);
        addRenderableWidget(new AbstractSliderButton(x, y, 150, rowHeight(),
                Component.literal(name + ": " + get.get() + unit), (get.get() - min) / (double) (max - min)) {
            @Override
            protected void updateMessage() {
                setMessage(Component.literal(name + ": " + (min + (int) Math.round(value * (max - min))) + unit));
            }

            @Override
            protected void applyValue() {
                set.accept(min + (int) Math.round(value * (max - min)));
            }
        });
    }

    private void footer(int row) {
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 - 154, rowY(row), 150, rowHeight()).build());
        addRenderableWidget(Button.builder(Component.literal(page == 0 ? "More settings..." : "Back"), button -> {
            page = page == 0 ? 1 : page == 3 ? 1 : page - 1;
            rebuildWidgets();
        }).bounds(width / 2 - 154 + 158, rowY(row), 150, rowHeight()).build());
    }

    private void morePage(RenderConfig.Data d) {
        toggle(0, 0, "Entity model shadows", () -> d.entityModelShadows, v -> d.entityModelShadows = v);
        toggle(1, 0, "Water de-tiling", () -> d.waterDetile, v -> d.waterDetile = v);
        slider(0, 1, "Soft edges", RenderConfig.MAX_SOFTNESS, () -> d.shadowSoftness, v -> d.shadowSoftness = v);
        intSlider(1, 1, "Shadow fade", 32, 192, " blocks", () -> d.shadowFade, v -> d.shadowFade = v);
        toggle(0, 2, "Ambient occlusion", () -> d.ambientOcclusion, v -> d.ambientOcclusion = v);
        slider(1, 2, "Occlusion", 1f, () -> d.aoStrength, v -> d.aoStrength = v);
        toggle(0, 3, "Chromatic aberration", () -> d.chromatic, v -> d.chromatic = v);
        slider(1, 3, "Aberration", 1f, () -> d.chromaticStrength, v -> d.chromaticStrength = v);
        toggle(0, 4, "Film grain", () -> d.grain, v -> d.grain = v);
        slider(1, 4, "Grain", 1f, () -> d.grainStrength, v -> d.grainStrength = v);
        slider(0, 5, "Exposure", 2f, () -> d.exposure, v -> d.exposure = v);
        slider(1, 5, "Contrast", 2f, () -> d.contrast, v -> d.contrast = v);
        slider(0, 6, "Saturation", 2f, () -> d.saturation, v -> d.saturation = v);
        slider(1, 6, "Vignette", 1f, () -> d.vignette, v -> d.vignette = v);
        intSlider(0, 7, "Shadow distance", 16, 128, " blocks", () -> d.shadowDistance, v -> d.shadowDistance = v);
        slider(1, 7, "God rays", 1f, () -> d.godRayStrength, v -> d.godRayStrength = v);
        addRenderableWidget(Button.builder(Component.literal("Sky and the End..."), button -> {
            page = 2;
            rebuildWidgets();
        }).bounds(width / 2 - 154, rowY(8), 150, rowHeight()).build());
        addRenderableWidget(Button.builder(Component.literal("Upscaling and frames..."), button -> {
            page = 3;
            rebuildWidgets();
        }).bounds(width / 2 - 154 + 158, rowY(8), 150, rowHeight()).build());
        footer(9);
    }

    /** FSR's quality modes: the world's size as a fraction of the window's. */
    private static final int[] MODE_PERCENT = {100, 77, 67, 59, 50, 33};
    private static final String[] MODE_NAME = {"Native", "Ultra Quality", "Quality", "Balanced", "Performance", "Ultra Performance"};

    private static String modeName(int percent) {
        for (int i = 0; i < MODE_PERCENT.length; i++) {
            if (Math.abs(MODE_PERCENT[i] - percent) <= 1) return MODE_NAME[i];
        }
        return "Custom";
    }

    private void scalePage(RenderConfig.Data d) {
        toggle(0, 0, "Upscaling", () -> d.upscaling, v -> d.upscaling = v);
        addRenderableWidget(Button.builder(Component.literal("Mode: " + modeName(Math.round(d.renderScale * 100))), button -> {
            int now = Math.round(d.renderScale * 100), next = 1;
            for (int i = 0; i < MODE_PERCENT.length; i++) {
                if (Math.abs(MODE_PERCENT[i] - now) <= 1) next = (i + 1) % MODE_PERCENT.length;
            }
            d.renderScale = MODE_PERCENT[next] / 100f;
            rebuildWidgets();
        }).bounds(width / 2 - 154 + 158, rowY(0), 150, rowHeight()).build());
        intSlider(0, 1, "Render scale", 33, 100, "%", () -> Math.round(d.renderScale * 100), v -> d.renderScale = v / 100f);
        toggle(1, 1, "FSR 1.0", () -> d.fsr, v -> d.fsr = v);
        slider(0, 2, "Sharpening", 1f, () -> d.sharpness, v -> d.sharpness = v);
        toggle(0, 3, "Frame reprojection", () -> d.reprojection, v -> d.reprojection = v);
        intSlider(1, 3, "Generated frames", 1, 3, "", () -> d.generatedFrames, v -> d.generatedFrames = v);
        footer(5);
    }

    private void skyPage(RenderConfig.Data d) {
        toggle(0, 0, "End sky and light", () -> d.endAtmosphere, v -> d.endAtmosphere = v);
        toggle(1, 0, "Dramatic black hole", () -> d.endDramatic, v -> d.endDramatic = v);
        toggle(0, 1, "End portal effect", () -> d.endPortalEffect, v -> d.endPortalEffect = v);
        toggle(1, 1, "Night sky extras", () -> d.nightSky, v -> d.nightSky = v);
        toggle(0, 2, "Nether portal effect", () -> d.netherPortalEffect, v -> d.netherPortalEffect = v);
        slider(1, 2, "End portal particles", 1f, () -> d.endPortalParticles, v -> d.endPortalParticles = v);
        toggle(0, 3, "Dramatic sun and moon", () -> d.dramaticSky, v -> d.dramaticSky = v);
        toggle(1, 3, "Crying obsidian glow", () -> d.cryingAura, v -> d.cryingAura = v);
        toggle(0, 4, "Eventide galaxy", () -> d.eventide, v -> d.eventide = v);
        slider(1, 4, "Eventide glow", 1.5f, () -> d.eventideGlow, v -> d.eventideGlow = v);
        intSlider(0, 5, "Eventide detail", 0, 3, "", () -> d.eventideDetail, v -> d.eventideDetail = v);
        footer(6);
    }

    @Override
    protected void init() {
        RenderConfig.Data d = RenderConfig.settings;
        if (page == 1) {
            morePage(d);
            return;
        }
        if (page == 2) {
            skyPage(d);
            return;
        }
        if (page == 3) {
            scalePage(d);
            return;
        }
        addRenderableWidget(Button.builder(Component.literal("Preset: " + d.preset), button -> {
            RenderConfig.Preset[] all = RenderConfig.Preset.values();
            RenderConfig.Preset current = RenderConfig.Preset.valueOf(d.preset);
            RenderConfig.apply(all[(current.ordinal() + 1) % all.length]);
            rebuildWidgets();
        }).bounds(width / 2 - 154, top(), 150, rowHeight()).build());
        addRenderableWidget(Button.builder(label("Pioneers Renderer", d.enabled), button -> {
            org.pioneers.renderer.PioneersRenderer.setEnabled(!d.enabled);
            button.setMessage(label("Pioneers Renderer", d.enabled));
        }).bounds(width / 2 - 154 + 158, top(), 150, rowHeight()).build());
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
        pixels(width / 2 + 4, rowY(5), "Shadow", () -> d.shadowPixels, v -> d.shadowPixels = v);
        pixels(width / 2 + 80, rowY(5), "Light", () -> d.lightPixels, v -> d.lightPixels = v);
        slider(0, 6, "Water strength", 1f, () -> d.waterStrength, v -> d.waterStrength = v);
        slider(1, 6, "Trim glow", 1f, () -> d.trimGlowStrength, v -> d.trimGlowStrength = v);
        slider(0, 7, "Shadow darkness", 1f, () -> d.shadowStrength, v -> d.shadowStrength = v);
        slider(1, 7, "Bloom", 1f, () -> d.bloomStrength, v -> d.bloomStrength = v);
        toggle(0, 8, "Far shadows", () -> d.farShadows, v -> d.farShadows = v);
        toggle(1, 8, "Far obsidian glow", () -> d.farGlow, v -> d.farGlow = v);
        footer(9);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (org.pioneers.renderer.PioneersRenderer.legacyScreens) graphics.fill(0, 0, width, height, 0x80000000);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, compact() ? 12 : 20, 0xFFFFFFFF);
        if (page == 3) {
            // what the two features do, and what they cost
            String[] notes = {
                    "Upscaling draws the world smaller and scales it up with AMD FSR 1.0. The interface and the picture's edges stay sharp. Not used with Fabulous graphics.",
                    "Frame reprojection shows the last real frame turned to your view between real ones: turning is smoother and the world is drawn less often. Things that move, and the hand, update only on real frames."};
            int y = rowY(5) + rowHeight() + 8;
            for (String note : notes) {
                for (var line : font.split(Component.literal(note), Math.min(width - 40, 360))) {
                    graphics.drawString(font, line, width / 2 - Math.min(width - 40, 360) / 2, y, 0xFFAAAAAA, false);
                    y += 10;
                }
                y += 4;
            }
        }
    }

    @Override
    public void onClose() {
        RenderConfig.save();
        minecraft.setScreen(parent);
    }
}
