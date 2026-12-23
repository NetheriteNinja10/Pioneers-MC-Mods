package org.pioneers.beta.render;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.pioneers.beta.Beta;
import org.pioneers.utility.core.Opt;

/**
 * The scene editor, for setting up a screenshot: hold the time of day, clear the weather, and place coloured lights
 * that only you see. The lights are kept for each world.
 */
public final class Scene {
    public static final class Data {
        @Opt(value = "Hold the time of day", note = "only what you see; the world goes on")
        public boolean holdTime = false;
        @Opt(value = "Time", note = "0 sunrise, 6000 noon, 18000 midnight", max = 24000, step = 250)
        public int time = 1000;
        @Opt("Clear the weather")
        public boolean clearWeather = false;
        @Opt(value = "New light colour", colour = true)
        public int lightColour = 0xFF66AAFF;
        @Opt(value = "New light strength", min = 1, max = 23, step = 1)
        public int lightStrength = 15;
    }

    public record Light(double x, double y, double z, int colour, int level) {
    }

    public static final Data settings = new Data();
    /** true while a frame is being drawn: the held time and clear weather apply only then */
    public static boolean drawing;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, List<Light>> worlds;

    private Scene() {
    }

    private static Path file() {
        return Beta.configDir().resolve("scene.json");
    }

    private static Map<String, List<Light>> worlds() {
        if (worlds == null) {
            try {
                if (Files.exists(file())) {
                    worlds = GSON.fromJson(Files.readString(file()), new TypeToken<Map<String, List<Light>>>() {
                    }.getType());
                }
            } catch (IOException | RuntimeException e) {
                Beta.LOGGER.warn("cannot read the scene lights: {}", e.toString());
            }
            if (worlds == null) worlds = new LinkedHashMap<>();
        }
        return worlds;
    }

    private static String world() {
        Minecraft mc = Beta.minecraft();
        if (mc.world == null) return "";
        String name = mc.isWorldRemote() ? "server " + mc.options.lastServer : "world " + mc.world.getProperties().getName();
        return name + " " + mc.world.dimension.id;
    }

    /** the lights placed in the world being played */
    public static List<Light> lights() {
        return worlds().getOrDefault(world(), List.of());
    }

    public static void place() {
        Minecraft mc = Beta.minecraft();
        if (mc.player == null) return;
        worlds().computeIfAbsent(world(), k -> new ArrayList<>())
                .add(new Light(mc.player.x, mc.player.y, mc.player.z, settings.lightColour & 0xFFFFFF, settings.lightStrength));
        save();
    }

    public static void removeNearest() {
        Minecraft mc = Beta.minecraft();
        List<Light> here = worlds().get(world());
        if (mc.player == null || here == null || here.isEmpty()) return;
        here.remove(here.stream().min(Comparator.comparingDouble(l -> (l.x - mc.player.x) * (l.x - mc.player.x)
                + (l.y - mc.player.y) * (l.y - mc.player.y) + (l.z - mc.player.z) * (l.z - mc.player.z))).orElseThrow());
        save();
    }

    public static void removeAll() {
        worlds().remove(world());
        save();
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(worlds));
        } catch (IOException e) {
            Beta.LOGGER.warn("cannot save the scene lights: {}", e.toString());
        }
    }
}
