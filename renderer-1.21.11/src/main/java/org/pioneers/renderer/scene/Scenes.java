package org.pioneers.renderer.scene;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.RenderConfig;

/**
 * The scene in use: one file for each world, server or replay (config/pioneers_renderer/scenes). Each frame the
 * renderer is handed a copy of the settings with the scene's values in it, and the player's own are put back after.
 */
public final class Scenes {
    /** A place to take a picture from, with the lighting that goes with it. */
    public static final class Spot {
        public String name = "";
        public double x, y, z;
        public float yaw, pitch;
        public Scene scene = new Scene();
    }

    public static final class Saved {
        public boolean on = true;
        /** The lighting when there is no timeline. */
        public Scene scene = new Scene();
        public Timeline timeline = new Timeline();
        public List<Spot> spots = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path dir;
    private static String key = "";
    private static Saved saved = new Saved();
    private static boolean dirty;
    /** A change made while the timeline rules, not yet kept as a keyframe. */
    private static Scene draft;
    private static double draftTick;
    private static double tick;
    private static boolean replay;

    private static RenderConfig.Data players;
    private static Scene shown;
    private static long time = -1;
    private static float rain = -1, fov = 0, heading = 0;
    private static final float[] SUNLIGHT = {1, 1, 1};

    private static int shotIn;
    private static boolean shotHidGui;

    private Scenes() {
    }

    public static void init(Path configDir) {
        dir = configDir.resolve("scenes");
    }

    public static Saved saved() {
        return saved;
    }

    public static boolean inReplay() {
        return replay;
    }

    public static double tick() {
        return tick;
    }

    /** True while the lighting follows keyframes. */
    public static boolean onTimeline() {
        return replay && !saved.timeline.keys.isEmpty();
    }

    public static boolean hasDraft() {
        return draft != null;
    }

    /** The scene as it is at this moment, on or off. */
    public static Scene current() {
        if (!onTimeline()) return saved.scene;
        return draft != null ? draft : saved.timeline.sample(tick, Scenes::game);
    }

    /** The scene to change. Call {@link #changed} afterwards. */
    public static Scene edit() {
        saved.on = true;
        if (!onTimeline()) return saved.scene;
        if (draft == null) draft = saved.timeline.sample(tick, Scenes::game).copy();
        draftTick = tick;
        return draft;
    }

    public static void changed() {
        dirty = true;
    }

    /** Keeps the lighting on screen as a keyframe at this moment. */
    public static void addKey() {
        saved.timeline.put(tick, current());
        draft = null;
        saved.on = true;
        changed();
    }

    public static void removeKey(Timeline.Key k) {
        // the last key's lighting stays as the scene without a timeline
        if (saved.timeline.keys.size() == 1) saved.scene = k.scene.copy();
        saved.timeline.keys.remove(k);
        draft = null;
        changed();
    }

    public static void reset() {
        if (onTimeline()) {
            draft = new Scene();
            draftTick = tick;
        } else {
            saved.scene = new Scene();
        }
        changed();
    }

    /** What a value is when the scene leaves it alone. */
    public static float game(Param param) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        return switch (param) {
            case TIME -> level == null ? 6000 : (float) (level.getLevelData().getDayTime() % 24000);
            case SUN_HEADING -> 0;
            case RAIN -> level == null ? 0 : level.getLevelData().isRaining() ? 1 : 0;
            case FOV -> mc.options.fov().get();
            default -> param.ofSettings(players != null ? players : RenderConfig.settings);
        };
    }

    public static void save() {
        if (!dirty || key.isEmpty() || dir == null) return;
        dirty = false;
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(key + ".json"), GSON.toJson(saved), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PioneersRenderer.LOGGER.warn("Could not save the scene", e);
        }
    }

    private static String keyNow(Minecraft mc) {
        if (mc.level == null) return "";
        if (Replay.open()) return "replay-" + Replay.id();
        String name = mc.getSingleplayerServer() != null
                ? "world-" + mc.getSingleplayerServer().getWorldData().getLevelName()
                : mc.getCurrentServer() != null ? "server-" + mc.getCurrentServer().ip : "other";
        return name.replaceAll("[^A-Za-z0-9._ -]", "_");
    }

    /** Looks for the world changing underneath, once a tick. */
    public static void clientTick(Minecraft mc) {
        String now = keyNow(mc);
        if (now.equals(key)) return;
        save();
        key = now;
        saved = new Saved();
        draft = null;
        replay = now.startsWith("replay-");
        time = -1;
        rain = -1;
        fov = 0;
        heading = 0;
        if (key.isEmpty() || dir == null) return;
        Path file = dir.resolve(key + ".json");
        if (!Files.exists(file)) return;
        try {
            Saved read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Saved.class);
            if (read != null) saved = read;
            // a world opened again looks as it always does until the scene is switched on; a replay keeps its scene
            if (!replay) saved.on = false;
        } catch (IOException | RuntimeException e) {
            PioneersRenderer.LOGGER.warn("Could not read {}", file, e);
        }
    }

    /** Before the frame is drawn. */
    public static void beginFrame() {
        endFrame();
        time = -1;
        rain = -1;
        fov = 0;
        heading = 0;
        SUNLIGHT[0] = SUNLIGHT[1] = SUNLIGHT[2] = 1;
        shown = null;
        if (Minecraft.getInstance().level == null || !PioneersRenderer.enabled()) return;
        if (replay) {
            tick = Replay.tick();
            if (draft != null && Math.abs(tick - draftTick) > 2) draft = null;
        }
        boolean exporting = replay && Replay.exporting();
        Scene scene = saved.on ? current() : null;
        if ((scene == null || scene.isEmpty()) && !exporting) return;

        players = RenderConfig.settings;
        RenderConfig.Data used = players.copy();
        // an exported frame has to be drawn, not made out of the one before
        if (exporting) used.reprojection = false;
        if (scene != null) {
            shown = scene;
            for (Param param : Param.values()) {
                Float value = scene.values.get(param.name());
                if (value == null) continue;
                if (param.grades() && !used.grading) {
                    used.grading = true;
                    used.exposure = used.contrast = used.saturation = 1;
                    used.vignette = 0;
                }
                param.apply(used, value);
                switch (param) {
                    case TIME -> time = Math.round(value);
                    case SUN_HEADING -> heading = value;
                    case RAIN -> rain = value;
                    case FOV -> fov = value;
                    case SUN_RED -> SUNLIGHT[0] = value;
                    case SUN_GREEN -> SUNLIGHT[1] = value;
                    case SUN_BLUE -> SUNLIGHT[2] = value;
                    default -> {
                    }
                }
            }
        }
        RenderConfig.settings = used;
    }

    /** After the frame: the player's own settings come back. */
    public static void endFrame() {
        if (players == null) return;
        RenderConfig.settings = players;
        players = null;
    }

    /** The world time to show, or -1 for the real one. */
    public static long time() {
        return time;
    }

    /** How hard it rains, 0 to 1, or -1 for the real weather. */
    public static float rain() {
        return rain;
    }

    /** The field of view to use, or 0 for the player's. */
    public static float fov() {
        return fov;
    }

    /** How far the sun's path is turned about the vertical, in degrees. */
    public static float heading() {
        return heading;
    }

    public static float[] sunlight() {
        return SUNLIGHT;
    }

    public static List<Scene.Lamp> lights() {
        return shown == null ? List.of() : shown.lights;
    }

    public static Spot saveSpot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Spot spot = new Spot();
        spot.name = name;
        Vec3 at = mc.player.position();
        spot.x = at.x;
        spot.y = at.y;
        spot.z = at.z;
        spot.yaw = mc.player.getYRot();
        spot.pitch = mc.player.getXRot();
        spot.scene = current().copy();
        saved.spots.add(spot);
        changed();
        return spot;
    }

    /** Takes the spot's lighting, and goes there where that can be done. Says so when it cannot. */
    public static void goTo(Spot spot) {
        Scene target = edit();
        target.values = spot.scene.copy().values;
        target.lights = spot.scene.copy().lights;
        changed();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (replay) {
            player.snapTo(spot.x, spot.y, spot.z, spot.yaw, spot.pitch);
        } else if (mc.getSingleplayerServer() != null || player.isSpectator()) {
            player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f %.2f %.2f",
                    spot.x, spot.y, spot.z, spot.yaw, spot.pitch));
        } else {
            player.displayClientMessage(Component.literal(String.format("Lighting loaded. The spot is at %.0f %.0f %.0f",
                    spot.x, spot.y, spot.z)), false);
        }
    }

    /** A picture without the interface, a few frames from now so that the screen and menus are gone. */
    public static void screenshot() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        if (shotIn == 0) shotHidGui = mc.options.hideGui;
        mc.options.hideGui = true;
        shotIn = 4;
    }

    public static void afterRender() {
        if (shotIn == 0 || --shotIn > 0) return;
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(),
                message -> mc.execute(() -> mc.gui.getChat().addMessage(message)));
        mc.options.hideGui = shotHidGui;
    }
}
