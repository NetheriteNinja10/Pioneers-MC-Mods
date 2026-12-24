package org.pioneers.renderer.compat;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPointForge;
import net.caffeinemc.mods.sodium.api.config.option.OptionImpact;
import net.caffeinemc.mods.sodium.api.config.structure.BooleanOptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.EnumOptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.IntegerOptionBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ModOptionsBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionGroupBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.OptionPageBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;

/**
 * Adds the renderer's settings to Sodium's Video Settings screen as their own tabs
 * (entrypoint "sodium:config_api_user"). Everything applies at once and is saved with the screen.
 */
@ConfigEntryPointForge("pioneers_renderer")
public final class SodiumConfig implements ConfigEntryPoint {
    private ConfigBuilder builder;

    @Override
    public void registerConfigLate(ConfigBuilder config) {
        this.builder = config;
        RenderConfig.Data d = RenderConfig.settings;
        ModOptionsBuilder mod = config.registerOwnModOptions().setName("Pioneers Renderer");

        OptionPageBuilder lighting = config.createOptionPage().setName(Component.literal("Light and shadows"));
        lighting.addOptionGroup(group()
                .addOption(master())
                .addOption(preset())
                .addOption(bool("sky_light", "Sky light colour", "Sky light takes the colour of the time of day, weather and dimension.",
                        OptionImpact.LOW, () -> d.skyLight, v -> d.skyLight = v))
                .addOption(bool("end_atmosphere", "End sky and light", "The End gets its own sky, and a star that lights it and casts shadows.",
                        OptionImpact.LOW, () -> d.endAtmosphere, v -> d.endAtmosphere = v))
                .addOption(bool("end_dramatic", "Dramatic black hole", "A larger black hole that bends the sky around it and throws out jets.",
                        OptionImpact.LOW, () -> d.endDramatic, v -> d.endDramatic = v))
                .addOption(bool("eventide", "Eventide galaxy", "The Eventide dimension gets its own sky, a black hole that bends light, and light from its stars.",
                        OptionImpact.MEDIUM, () -> d.eventide, v -> d.eventide = v))
                .addOption(percent("eventide_glow", "Eventide glow", "How strongly Eventide's stars, disc and jets glow and move.",
                        OptionImpact.LOW, 150, () -> d.eventideGlow, v -> d.eventideGlow = v))
                .addOption(integer("eventide_detail", "Eventide detail", "How finely light around the black hole is followed.",
                        OptionImpact.MEDIUM, 0, 3, 1, n -> Component.literal(new String[] {"Low", "Medium", "High", "Ultra"}[n]),
                        () -> d.eventideDetail, v -> d.eventideDetail = v))
                .addOption(bool("end_portal", "End portal effect", "End portals and gateways become a deep, moving void with rising sparks.",
                        OptionImpact.LOW, () -> d.endPortalEffect, v -> d.endPortalEffect = v))
                .addOption(percent("end_portal_particles", "End portal particles", "Smoke and sparks above end portals. 0% turns them off.",
                        OptionImpact.LOW, 100, () -> d.endPortalParticles, v -> d.endPortalParticles = v))
                .addOption(bool("nether_portal", "Nether portal effect", "Nether portals become a swirling violet depth with a glowing rim.",
                        OptionImpact.LOW, () -> d.netherPortalEffect, v -> d.netherPortalEffect = v))
                .addOption(bool("night_sky", "Night sky extras", "More stars, a faint band of them and far-off planets in the overworld at night.",
                        OptionImpact.LOW, () -> d.nightSky, v -> d.nightSky = v))
                .addOption(bool("dramatic_sky", "Dramatic sun and moon", "The sun and moon are drawn several times larger, and larger still near the horizon.",
                        OptionImpact.LOW, () -> d.dramaticSky, v -> d.dramaticSky = v))
                .addOption(bool("crying_aura", "Crying obsidian glow", "A faint violet glow around crying obsidian.",
                        OptionImpact.LOW, () -> d.cryingAura, v -> d.cryingAura = v)));
        lighting.addOptionGroup(group()
                .addOption(bool("shadows", "Sun and moon shadows", "Rays are traced through the loaded blocks towards the sun or moon.",
                        OptionImpact.HIGH, () -> d.shadows, v -> d.shadows = v))
                .addOption(bool("entity_shadows", "Entity shadows", "Mobs, players and items cast shadows too.",
                        OptionImpact.LOW, () -> d.entityShadows, v -> d.entityShadows = v))
                        .addOption(bool("far_shadows", "Far shadows", "Sun and moon shadows out to the horizon, including on Voxy's terrain.",
                                OptionImpact.LOW, () -> d.farShadows, v -> d.farShadows = v))
                        .addOption(bool("far_glow", "Far crying obsidian glow", "Crying obsidian you have seen glows from very far away.",
                                OptionImpact.LOW, () -> d.farGlow, v -> d.farGlow = v))
                .addOption(percent("shadow_strength", "Shadow darkness", "How dark the sunlit/shadowed difference is.",
                        OptionImpact.LOW, 100, () -> d.shadowStrength, v -> d.shadowStrength = v))
                .addOption(integer("shadow_pixels", "Pixelated shadows", "Shadow texels per block. Lower is blockier, off is smooth.",
                        OptionImpact.LOW, 0, 32, 1, n -> n == 0 ? Component.literal("Smooth") : Component.literal(n + " per block"),
                        () -> d.shadowPixels, v -> d.shadowPixels = v))
                .addOption(integer("light_pixels", "Pixelated light", "Block, moving and entity light texels per block. Off is smooth.",
                        OptionImpact.LOW, 0, 32, 1, n -> n == 0 ? Component.literal("Smooth") : Component.literal(n + " per block"),
                        () -> d.lightPixels, v -> d.lightPixels = v))
                .addOption(bool("light_stacking", "Light stacking", "Light sources near each other make each other brighter and reach further.",
                        OptionImpact.MEDIUM, () -> d.lightStacking > 0, v -> d.lightStacking = v ? 1 : 0))
                .addOption(integer("shadow_rays", "Shadow softness rays", "Rays per pixel near shadow edges. More give smoother, wider edges.",
                        OptionImpact.HIGH, 1, 8, 1, n -> Component.literal(n + (n == 1 ? " ray" : " rays")),
                        () -> d.shadowRays, v -> d.shadowRays = v))
                .addOption(integer("shadow_distance", "Shadow distance", "How far a shadow ray travels.",
                        OptionImpact.MEDIUM, 16, 128, 8, n -> Component.literal(n + " blocks"),
                        () -> d.shadowDistance, v -> d.shadowDistance = v))
                .addOption(bool("entity_model_shadows", "Entity model shadows", "Entities cast the shape of their model, not their bounding box.",
                        OptionImpact.LOW, () -> d.entityModelShadows, v -> d.entityModelShadows = v))
                .addOption(integer("shadow_fade", "Shadow fade distance", "Shadows fade out towards this distance.",
                        OptionImpact.LOW, 32, 192, 8, n -> Component.literal(n + " blocks"),
                        () -> d.shadowFade, v -> d.shadowFade = v))
                .addOption(integer("shadow_softness", "Soft shadow edges", "Width of the edge fade; it grows with the distance to what casts the shadow. Costs nothing.",
                        OptionImpact.LOW, 0, Math.round(RenderConfig.MAX_SOFTNESS * 100f), 1, n -> Component.literal(n + "%"), () -> Math.round(d.shadowSoftness * 100f), v -> d.shadowSoftness = v / 100f))
                .addOption(percent("shadow_edge", "Soft shadow floor", "Raises how bright barely shadowed surfaces stay (percent above 100 is an exponent).",
                        OptionImpact.LOW, 300, () -> d.shadowEdge, v -> d.shadowEdge = v)));
        mod.addPage(lighting);

        OptionPageBuilder effects = config.createOptionPage().setName(Component.literal("Effects"));
        effects.addOptionGroup(group()
                .addOption(bool("water", "Water effects", "Waves, sky reflection and sun glints on water.",
                        OptionImpact.LOW, () -> d.water, v -> d.water = v))
                .addOption(bool("water_detile", "Water de-tiling", "Breaks up the repeat of the water texture. Costs three extra texture reads on the water surface.",
                        OptionImpact.LOW, () -> d.waterDetile, v -> d.waterDetile = v))
                .addOption(percent("water_strength", "Water strength", "How strong the water effects are.",
                        OptionImpact.LOW, 100, () -> d.waterStrength, v -> d.waterStrength = v))
                .addOption(bool("trim_glow", "Glowing armor trims", "Armor trims stay bright in the dark.",
                        OptionImpact.LOW, () -> d.trimGlow, v -> d.trimGlow = v))
                .addOption(percent("trim_glow_strength", "Trim glow strength", "0 is vanilla lighting, 100 is full brightness.",
                        OptionImpact.LOW, 100, () -> d.trimGlowStrength, v -> d.trimGlowStrength = v)));
        effects.addOptionGroup(group()
                .addOption(bool("bloom", "Bloom", "Glow around bright parts of the picture.",
                        OptionImpact.MEDIUM, () -> d.bloom, v -> d.bloom = v))
                .addOption(percent("bloom_strength", "Bloom strength", "How strong the glow is.", OptionImpact.LOW, 100, () -> d.bloomStrength, v -> d.bloomStrength = v))
                .addOption(bool("god_rays", "God rays", "Light shafts through gaps in terrain and trees.",
                        OptionImpact.MEDIUM, () -> d.godRays, v -> d.godRays = v))
                .addOption(percent("god_ray_strength", "God ray strength", "How strong the light shafts are.", OptionImpact.LOW, 100, () -> d.godRayStrength, v -> d.godRayStrength = v))
                .addOption(bool("lens_flare", "Lens flare", "Only while the sun is actually visible.",
                        OptionImpact.LOW, () -> d.lensFlare, v -> d.lensFlare = v))
                .addOption(percent("flare_strength", "Lens flare strength", "How strong the flare is.", OptionImpact.LOW, 100, () -> d.flareStrength, v -> d.flareStrength = v))
                .addOption(bool("fog", "Haze", "Atmospheric haze warmed towards the sun.",
                        OptionImpact.LOW, () -> d.fog, v -> d.fog = v))
                .addOption(percent("fog_strength", "Haze strength", "How thick the haze is.", OptionImpact.LOW, 200, () -> d.fogStrength, v -> d.fogStrength = v)));
        effects.addOptionGroup(group()
                .addOption(bool("grading", "Tone mapping and grading", "Exposure, contrast, saturation and vignette.",
                        OptionImpact.LOW, () -> d.grading, v -> d.grading = v))
                .addOption(percent("exposure", "Exposure", "Overall brightness of the picture.", OptionImpact.LOW, 200, () -> d.exposure, v -> d.exposure = v))
                .addOption(percent("contrast", "Contrast", "Difference between dark and bright areas.", OptionImpact.LOW, 200, () -> d.contrast, v -> d.contrast = v))
                .addOption(percent("saturation", "Saturation", "How vivid the colours are.", OptionImpact.LOW, 200, () -> d.saturation, v -> d.saturation = v))
                .addOption(percent("vignette", "Vignette", "Darkening towards the screen corners.", OptionImpact.LOW, 100, () -> d.vignette, v -> d.vignette = v)));
        effects.addOptionGroup(group()
                .addOption(bool("ao", "Ambient occlusion", "Darkens creases and corners from the depth buffer. Eight depth reads per pixel.",
                        OptionImpact.MEDIUM, () -> d.ambientOcclusion, v -> d.ambientOcclusion = v))
                .addOption(percent("ao_strength", "Occlusion strength", "How dark the creases get.", OptionImpact.LOW, 100, () -> d.aoStrength, v -> d.aoStrength = v))
                .addOption(bool("chromatic", "Chromatic aberration", "Colour fringes towards the screen edges. Nearly free; off by default.",
                        OptionImpact.LOW, () -> d.chromatic, v -> d.chromatic = v))
                .addOption(percent("chromatic_strength", "Aberration strength", "How far the colours drift apart.", OptionImpact.LOW, 100, () -> d.chromaticStrength, v -> d.chromaticStrength = v))
                .addOption(bool("grain", "Film grain", "Fine noise over the picture. Nearly free; off by default.",
                        OptionImpact.LOW, () -> d.grain, v -> d.grain = v))
                .addOption(percent("grain_strength", "Grain strength", "How visible the noise is.", OptionImpact.LOW, 100, () -> d.grainStrength, v -> d.grainStrength = v)));
        mod.addPage(effects);

        OptionPageBuilder scaling = config.createOptionPage().setName(Component.literal("Upscaling"));
        scaling.addOptionGroup(group()
                .addOption(bool("upscaling", "Upscaling", "Draws the world smaller and scales it up to the window; the interface stays sharp. Not used with Fabulous graphics.",
                        OptionImpact.LOW, () -> d.upscaling, v -> d.upscaling = v))
                .addOption(integer("render_scale", "Render scale", "The world's size as a share of the window's. 67 is FSR's Quality mode, 50 its Performance mode.",
                        OptionImpact.HIGH, 35, 100, 1, n -> Component.literal(n + "%"),
                        () -> Math.round(d.renderScale * 100f), v -> d.renderScale = v / 100f))
                .addOption(bool("fsr", "FSR 1.0", "AMD's edge adaptive upscaler and sharpener. Off is a plain bilinear stretch.",
                        OptionImpact.LOW, () -> d.fsr, v -> d.fsr = v))
                .addOption(percent("sharpness", "Sharpening", "FSR's contrast adaptive sharpening after the scale up.",
                        OptionImpact.LOW, 100, () -> d.sharpness, v -> d.sharpness = v)));
        scaling.addOptionGroup(group()
                .addOption(bool("reprojection", "Frame reprojection", "Between real frames, shows the last one turned to your view instead of drawing the world. Turning feels smoother and the world costs less; things that move, and the hand, update only on real frames.",
                        OptionImpact.LOW, () -> d.reprojection, v -> d.reprojection = v))
                .addOption(integer("generated_frames", "Generated frames", "How many frames in a row are made that way between two real ones.",
                        OptionImpact.LOW, 1, 3, 1, n -> Component.literal(String.valueOf(n)),
                        () -> d.generatedFrames, v -> d.generatedFrames = v)));
        mod.addPage(scaling);
    }

    private OptionGroupBuilder group() {
        return builder.createOptionGroup();
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("pioneers_renderer", name);
    }

    /** The master switch: off restores the plain Sodium renderer, live. */
    private BooleanOptionBuilder master() {
        return builder.createBooleanOption(id("enabled"))
                .setName(Component.literal("Pioneers Renderer"))
                .setTooltip(Component.literal("Turns the whole renderer on or off: coloured light, shadows, water, post effects. Off is plain Sodium with no extra work. Shaders reload when this changes."))
                .setStorageHandler(RenderConfig::save)
                .setImpact(OptionImpact.VARIES)
                .setDefaultValue(true)
                .setBinding(PioneersRenderer::setEnabled, PioneersRenderer::enabled);
    }

    private EnumOptionBuilder<RenderConfig.Preset> preset() {
        return builder.createEnumOption(id("preset"), RenderConfig.Preset.class)
                .setName(Component.literal("Quality preset"))
                .setTooltip(Component.literal("Sets every quality setting below. Changing a setting afterwards keeps the rest."))
                .setStorageHandler(RenderConfig::save)
                .setImpact(OptionImpact.VARIES)
                .setDefaultValue(RenderConfig.Preset.MEDIUM)
                .setElementNameProvider(p -> Component.literal(p.name().charAt(0) + p.name().substring(1).toLowerCase()))
                .setBinding(p -> {
                    if (!p.name().equals(RenderConfig.settings.preset)) RenderConfig.apply(p);
                }, () -> RenderConfig.Preset.valueOf(RenderConfig.settings.preset));
    }

    private BooleanOptionBuilder bool(String name, String title, String tip, OptionImpact impact,
            Supplier<Boolean> get, Consumer<Boolean> set) {
        return builder.createBooleanOption(id(name))
                .setName(Component.literal(title))
                .setTooltip(Component.literal(tip))
                .setStorageHandler(RenderConfig::save)
                .setImpact(impact)
                .setDefaultValue(defaultOf(get))
                .setBinding(set, get);
    }

    /**
     * What a setting is on a fresh install, for "reset to default": the getters read the live settings object, so its
     * fields are swapped for the defaults while one is read.
     */
    private static <T> T defaultOf(Supplier<T> get) {
        RenderConfig.Data live = RenderConfig.settings;
        RenderConfig.Data saved = new RenderConfig.Data();
        copy(live, saved);
        copy(new RenderConfig.Data(), live);
        try {
            return get.get();
        } finally {
            copy(saved, live);
        }
    }

    private static void copy(RenderConfig.Data from, RenderConfig.Data to) {
        try {
            for (java.lang.reflect.Field field : RenderConfig.Data.class.getFields()) field.set(to, field.get(from));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private IntegerOptionBuilder integer(String name, String title, String tip, OptionImpact impact, int min, int max,
            int step, net.caffeinemc.mods.sodium.api.config.option.ControlValueFormatter format, Supplier<Integer> get,
            Consumer<Integer> set) {
        return builder.createIntegerOption(id(name))
                .setName(Component.literal(title))
                .setTooltip(Component.literal(tip))
                .setStorageHandler(RenderConfig::save)
                .setImpact(impact)
                .setRange(min, max, step)
                .setValueFormatter(format)
                .setDefaultValue(defaultOf(get))
                .setBinding(set, get);
    }

    /** A float setting shown as a percentage slider in steps of five. */
    private IntegerOptionBuilder percent(String name, String title, String tip, OptionImpact impact, int max,
            Supplier<Float> get, Consumer<Float> set) {
        return integer(name, title, tip, impact, 0, max, 5, n -> Component.literal(n + "%"),
                () -> Math.round(get.get() * 100f), v -> set.accept(v / 100f));
    }
}
