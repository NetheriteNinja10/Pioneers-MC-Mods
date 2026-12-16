package org.pioneers.utility.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;

/**
 * Sharing cosmetics between players through a sync server (see sync-server/ in the mods repository). Nothing is sent
 * until the player publishes, and what others sent is held to fixed limits here, whatever the server says.
 * Public methods are for the main thread.
 */
public final class Sync {
    /** the most effects one player can share, and the most of each setting; the server checks the same */
    public static final int MOST_EFFECTS = 8, MOST_COUNT = 60, MOST_REPEATS = 4, MOST_FRAMES = 32;
    public static final int SHIELD_WIDTH = 64, SHIELD_HEIGHT = 128;
    private static final int MOST_PROFILE = 64 * 1024, MOST_SHIELD = 256 * 1024;
    private static final long REFRESH = 10 * 60_000;
    /** particles that blind, fill the screen or linger far too long are not accepted from others */
    private static final Set<String> BANNED = Set.of("minecraft:flash", "minecraft:elder_guardian",
            "minecraft:explosion_emitter", "minecraft:explosion", "minecraft:sonic_boom", "minecraft:campfire_cosy_smoke",
            "minecraft:campfire_signal_smoke", "minecraft:squid_ink", "minecraft:glow_squid_ink",
            "minecraft:gust_emitter_large", "minecraft:gust_emitter_small");

    private static final class Profile {
        long fetched;
        /** lookups in a row that failed: the next try comes sooner than a refresh would */
        int failures;
        List<Config.Emitter> effects = List.of();
        ImageStore.Loaded shield;
        Glints.Look glint;
        /** the sync server has granted this account the custom trim colour */
        boolean granted;
        /** and, separately, the glowing aura around trims */
        boolean aura;
        List<Trims.Entry> trims = List.of();
    }

    /** the account's own id (32 hex digits) while in a world, for finding out what it has been granted */
    private static String self = "";

    private static final Map<String, Profile> PROFILES = new HashMap<>();
    /** particles each player may still start, refilled over time; null key is everyone together */
    private static final Map<String, float[]> ALLOWANCE = new HashMap<>();
    private static ExecutorService network;
    private static String status = "";
    private static int ticks;
    private static String server = "";

    private Sync() {
    }

    public static String status() {
        return status;
    }

    private static synchronized ExecutorService network() {
        if (network == null) {
            network = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "pioneers-sync");
                thread.setDaemon(true);
                return thread;
            });
        }
        return network;
    }

    /** The server's address, or null when there is none to use. Plain http is only for a server on this computer. */
    static String address() {
        Config.Sync cfg = Config.data.sync;
        if (!cfg.enabled) return null;
        String url = cfg.server.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        boolean local = url.startsWith("http://127.0.0.1") || url.startsWith("http://localhost");
        return url.startsWith("https://") || local ? url : null;
    }

    static boolean particleAllowed(String id) {
        return !BANNED.contains(id.contains(":") ? id : "minecraft:" + id) && id.matches("[a-z0-9_.:/-]{1,64}");
    }

    private static float within(float v, float min, float max) {
        return Float.isFinite(v) ? Math.max(min, Math.min(max, v)) : min;
    }

    /** A copy of an effect held to the shared limits, or null when it may not be shared at all. */
    public static Config.Emitter limit(Config.Emitter from) {
        if (from == null || from.particle == null || !particleAllowed(from.particle) || from.trigger == null) return null;
        Config.Emitter e = from.copy();
        if (e.shape == null) e.shape = Config.Shape.SPHERE;
        if (e.motion == null) e.motion = Config.Motion.NONE;
        if (e.holding == null) e.holding = Config.Holding.MACE_OR_SPEAR;
        e.who = Config.Who.EVERYONE;
        e.count = Math.max(1, Math.min(MOST_COUNT, e.count));
        e.repeats = Math.max(1, Math.min(MOST_REPEATS, e.repeats));
        e.delay = Math.max(2, Math.min(20, e.delay));
        e.every = Math.max(2, Math.min(40, e.every));
        e.minSpeed = within(e.minSpeed, 0, 10);
        e.radius = within(e.radius, 0, 4);
        e.height = within(e.height, 0, 5);
        e.offsetY = within(e.offsetY, -2, 4);
        e.speed = within(e.speed, 0, 1);
        e.spread = within(e.spread, 0, 1.5f);
        e.spin = within(e.spin, 0, 90);
        e.turns = within(e.turns, 0.5f, 10);
        e.size = within(e.size, 0.1f, 2);
        return e;
    }

    /** Called every tick in a world: refills the allowances and looks up players that appeared. */
    public static void tick(Game game) {
        Config.Sync cfg = Config.data.sync;
        for (Map.Entry<String, float[]> a : ALLOWANCE.entrySet()) {
            float most = a.getKey() == null ? cfg.total : cfg.perPlayer;
            a.getValue()[0] = Math.min(most, a.getValue()[0] + most / 20f);
        }
        if (ticks++ % 40 != 0) return;
        String url = address();
        if (url == null || !url.equals(server)) {
            // switched off or another server: what the old one said no longer holds
            PROFILES.values().forEach(p -> ImageStore.release(p.shield));
            PROFILES.clear();
            server = url == null ? "" : url;
            if (url == null) return;
        }
        long now = System.currentTimeMillis();
        int started = 0;
        String me = game.playerId() == null ? "" : game.playerId().replace("-", "").toLowerCase();
        self = me.matches("[0-9a-f]{32}") ? me : "";
        if (!self.isEmpty()) {
            Profile mine = PROFILES.get(self);
            if (mine == null || now - mine.fetched >= wait(mine.failures)) {
                if (mine == null) PROFILES.put(self, mine = new Profile());
                mine.fetched = now;
                Profile profile = mine;
                network().execute(() -> fetch(game, url, me, profile, false));
            }
        }
        for (Game.Other other : game.players()) {
            String id = other.uuid().replace("-", "").toLowerCase();
            if (!id.matches("[0-9a-f]{32}") || cfg.hidden.contains(id)) continue;
            Profile known = PROFILES.get(id);
            if (known != null && now - known.fetched < wait(known.failures)) continue;
            if (known == null) PROFILES.put(id, known = new Profile());
            known.fetched = now;
            Profile profile = known;
            boolean shields = cfg.showShields;
            network().execute(() -> fetch(game, url, id, profile, shields));
            if (++started == 8) break;
        }
    }

    /**
     * How long a lookup stays good. A failed one (server restarting, a slow answer, a daily limit) is tried again after
     * 30 seconds and then ever less often, so that a bad moment does not hide a player's cosmetics for ten minutes.
     */
    static long wait(int failures) {
        return failures <= 0 ? REFRESH : Math.min(REFRESH, 30_000L << Math.min(failures - 1, 5));
    }

    /** the synced effects of another player; null when there are none to use */
    static List<Config.Emitter> effects(String uuid) {
        Config.Sync cfg = Config.data.sync;
        if (!cfg.enabled || !cfg.showFx) return null;
        String id = uuid.replace("-", "").toLowerCase();
        Profile p = PROFILES.get(id);
        if (p == null || p.effects.isEmpty() || cfg.hidden.contains(id)) return null;
        return p.effects.subList(0, Math.max(0, Math.min(p.effects.size(), cfg.effects)));
    }

    /** the texture of another player's shield image right now, or null */
    public static String shield(String uuid) {
        Config.Sync cfg = Config.data.sync;
        if (!cfg.enabled || !cfg.showShields) return null;
        String id = uuid.replace("-", "").toLowerCase();
        Profile p = PROFILES.get(id);
        return p == null || p.shield == null || cfg.hidden.contains(id) ? null : p.shield.frame(true);
    }

    /** whether the sync server has granted this account the custom trim colour; false until it has said so */
    public static boolean granted() {
        Profile p = PROFILES.get(self);
        return p != null && p.granted && Config.data.sync.enabled;
    }

    /** the same for the glowing aura, which is granted separately */
    public static boolean auraGranted() {
        Profile p = PROFILES.get(self);
        return p != null && p.aura && Config.data.sync.enabled;
    }

    /** the custom trim colours another player shares; none when they are hidden or the server did not grant them */
    static List<Trims.Entry> trims(String uuid) {
        Config.Sync cfg = Config.data.sync;
        if (!cfg.enabled || !cfg.showTrims) return List.of();
        String id = uuid.replace("-", "").toLowerCase();
        Profile p = PROFILES.get(id);
        return p == null || cfg.hidden.contains(id) ? List.of() : p.trims;
    }

    /** another player's enchant glint, or null for the game's */
    public static Glints.Look glint(String uuid) {
        Config.Sync cfg = Config.data.sync;
        if (!cfg.enabled || !cfg.showGlints) return null;
        String id = uuid.replace("-", "").toLowerCase();
        Profile p = PROFILES.get(id);
        return p == null || cfg.hidden.contains(id) ? null : p.glint;
    }

    /** whether one more particle of another player's may be started */
    static boolean allow(String uuid) {
        Config.Sync cfg = Config.data.sync;
        float[] one = ALLOWANCE.computeIfAbsent(uuid, k -> new float[] {cfg.perPlayer});
        float[] all = ALLOWANCE.computeIfAbsent(null, k -> new float[] {cfg.total});
        if (one[0] < 1 || all[0] < 1) return false;
        one[0]--;
        all[0]--;
        return true;
    }

    private static HttpURLConnection connect(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("User-Agent", "PioneersUtility");
        return c;
    }

    private static byte[] read(HttpURLConnection c, int most) throws IOException {
        try (InputStream in = c.getInputStream()) {
            byte[] bytes = in.readNBytes(most + 1);
            if (bytes.length > most) throw new IOException("answer too large");
            return bytes;
        }
    }

    private static void fetch(Game game, String url, String id, Profile profile, boolean shields) {
        try {
            HttpURLConnection c = connect(url + "/v1/players/" + id);
            if (c.getResponseCode() == 404) {
                game.runOnMain(() -> {
                    profile.failures = 0;
                    profile.effects = List.of();
                    profile.glint = null;
                    profile.granted = false;
                    profile.aura = false;
                    profile.trims = List.of();
                    ImageStore.release(profile.shield);
                    profile.shield = null;
                });
                return;
            }
            JsonObject json = JsonParser.parseString(new String(read(c, MOST_PROFILE), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            List<Config.Emitter> effects = effectsIn(json);
            Glints.Look glint = Glints.shared(json.get("glint"));
            boolean granted = json.has("granted") && json.get("granted").getAsBoolean();
            boolean aura = json.has("aura") && json.get("aura").getAsBoolean();
            List<Trims.Entry> trims = Trims.parse(json.get("trim"), granted, aura);
            Images.Animation picture = null;
            if (shields && json.has("shield") && json.get("shield").isJsonObject()) {
                JsonObject shield = json.getAsJsonObject("shield");
                String hash = shield.get("id").getAsString();
                if (hash.matches("[0-9a-f]{64}")) {
                    byte[] png = read(connect(url + "/v1/players/" + id + "/shield?v=" + hash), MOST_SHIELD);
                    if (hex("SHA-256", png).equals(hash)) picture = frames(png, shield.getAsJsonArray("delays"));
                }
            }
            Images.Animation image = picture;
            game.runOnMain(() -> {
                profile.failures = 0;
                profile.effects = effects;
                profile.glint = glint;
                profile.granted = granted;
                profile.aura = aura;
                profile.trims = trims;
                ImageStore.release(profile.shield);
                profile.shield = image == null ? null : ImageStore.register(image);
            });
        } catch (IOException | RuntimeException e) {
            System.err.println("pioneers_utility: sync lookup failed: " + e);
            // what was shown before stays; only the next try is brought forward
            game.runOnMain(() -> profile.failures++);
        }
    }

    static List<Config.Emitter> effectsIn(JsonObject profile) {
        List<Config.Emitter> out = new ArrayList<>();
        if (!profile.has("fx") || !profile.get("fx").isJsonArray()) return out;
        for (JsonElement element : profile.getAsJsonArray("fx")) {
            if (out.size() == MOST_EFFECTS) break;
            try {
                Config.Emitter e = limit(Config.GSON.fromJson(element, Config.Emitter.class));
                if (e != null && e.enabled) out.add(e);
            } catch (RuntimeException bad) {
                // one unreadable effect does not hide the rest
            }
        }
        return out;
    }

    /** a strip of shield frames, checked before it is decoded */
    private static Images.Animation frames(byte[] png, JsonArray delays) throws IOException {
        // the size is read from the PNG header, so an enormous picture is never unpacked
        if (png.length < 24 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') throw new IOException("not a PNG");
        int width = java.nio.ByteBuffer.wrap(png, 16, 4).getInt(), height = java.nio.ByteBuffer.wrap(png, 20, 4).getInt();
        int count = delays.size();
        if (width != SHIELD_WIDTH || count < 1 || count > MOST_FRAMES || height != SHIELD_HEIGHT * count) {
            throw new IOException("wrong shield image size");
        }
        BufferedImage strip = ImageIO.read(new ByteArrayInputStream(png));
        if (strip == null || strip.getWidth() != width || strip.getHeight() != height) throw new IOException("bad PNG");
        List<Images.Frame> frames = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int millis = Math.max(20, Math.min(5000, delays.get(i).getAsInt()));
            frames.add(new Images.Frame(strip.getRGB(0, i * SHIELD_HEIGHT, width, SHIELD_HEIGHT, null, 0, width), millis));
        }
        return new Images.Animation(width, SHIELD_HEIGHT, frames);
    }

    private static String hex(String algorithm, byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(algorithm).digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    /** The cropped shield image as a strip of frames in the shared format, with their delays. */
    static byte[] strip(Images.Animation from, float x, float y, float w, float h, List<Integer> delays) throws IOException {
        int step = (from.frames().size() + MOST_FRAMES - 1) / MOST_FRAMES;
        int count = (from.frames().size() + step - 1) / step;
        BufferedImage strip = new BufferedImage(SHIELD_WIDTH, SHIELD_HEIGHT * count, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = strip.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int sx = (int) (within(x, 0, 1) * from.width()), sy = (int) (within(y, 0, 1) * from.height());
        int sw = Math.max(1, Math.min(from.width() - sx, Math.round(w * from.width())));
        int sh = Math.max(1, Math.min(from.height() - sy, Math.round(h * from.height())));
        for (int i = 0; i < count; i++) {
            BufferedImage frame = new BufferedImage(from.width(), from.height(), BufferedImage.TYPE_INT_ARGB);
            frame.setRGB(0, 0, from.width(), from.height(), from.frames().get(i * step).argb(), 0, from.width());
            g.drawImage(frame, 0, i * SHIELD_HEIGHT, SHIELD_WIDTH, (i + 1) * SHIELD_HEIGHT, sx, sy, sx + sw, sy + sh, null);
            int millis = 0;
            for (int k = i * step; k < Math.min(from.frames().size(), (i + 1) * step); k++) millis += from.frames().get(k).millis();
            delays.add(Math.max(20, Math.min(5000, millis)));
        }
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(strip, "png", out);
        return out.toByteArray();
    }

    /** What publishing would send: the shared effects, and the shield image when there is one. */
    static JsonObject profile() throws IOException {
        Config.Sync cfg = Config.data.sync;
        JsonObject profile = new JsonObject();
        JsonArray effects = new JsonArray();
        if (cfg.shareFx) {
            for (Config.Emitter e : Config.data.particles) {
                Config.Emitter shared = e.enabled && e.who != Config.Who.OTHERS ? limit(e) : null;
                if (shared != null && effects.size() < MOST_EFFECTS) effects.add(Config.GSON.toJsonTree(shared));
            }
        }
        profile.add("fx", effects);
        if (cfg.shareGlint && Glints.own() != null) profile.add("glint", Glints.share(Glints.own()));
        if (cfg.shareTrim && (granted() || auraGranted())) {
            JsonArray trims = Trims.share(Trims.own());
            if (!trims.isEmpty()) profile.add("trim", trims);
        }
        Config.Banner banner = Config.data.banner;
        var file = Config.file("banners", banner.file);
        if (cfg.shareShield && banner.enabled && file != null && java.nio.file.Files.isRegularFile(file)) {
            List<Integer> delays = new ArrayList<>();
            byte[] png = strip(Images.load(file), banner.x, banner.y, banner.w, banner.h, delays);
            if (png.length > MOST_SHIELD) throw new IOException("the shield image is too detailed to share");
            JsonObject shield = new JsonObject();
            shield.addProperty("png", Base64.getEncoder().encodeToString(png));
            shield.add("delays", Config.GSON.toJsonTree(delays));
            profile.add("shield", shield);
        }
        return profile;
    }

    /** Sends the player's cosmetics to the server, or with remove, takes them away again. */
    public static void publish(Game game, boolean remove) {
        String url = address();
        if (url == null) {
            status = "Turn sync on and enter a server address first.";
            return;
        }
        status = "Sending...";
        // the account as it is right now: Essential and other account switchers change it while the game runs
        String name = game.playerName(), id = game.playerId();
        String profile;
        try {
            profile = (remove ? new JsonObject() : profile()).toString();
        } catch (IOException | RuntimeException e) {
            status = "Could not prepare: " + e.getMessage();
            return;
        }
        network().execute(() -> {
            String result = send(game, url, name, id, profile, remove);
            game.runOnMain(() -> status = result);
        });
    }

    /** The text that is signed: the account, the time (so an old request cannot be sent again later) and the profile. */
    static String signedText(String id, long time, String profile) {
        return String.join("\n", "pioneers-sync-v1", id, Long.toString(time), profile);
    }

    private static String send(Game game, String url, String name, String id, String profile, boolean remove) {
        try {
            // proved with the chat key pair the game holds for this account: Mojang certified its public half, so the
            // server learns the account without ever asking Mojang (which refuses Cloudflare) and without any token
            long time = System.currentTimeMillis();
            Game.Signed signed = game.sign(signedText(id, time, profile).getBytes(StandardCharsets.UTF_8));
            Base64.Encoder b64 = Base64.getEncoder();
            JsonObject cert = new JsonObject();
            cert.addProperty("expires", signed.expires());
            cert.addProperty("key", b64.encodeToString(signed.key()));
            cert.addProperty("sig", b64.encodeToString(signed.keySignature()));
            JsonObject body = new JsonObject();
            body.addProperty("id", id);
            body.addProperty("time", time);
            body.add("cert", cert);
            body.addProperty("profile", profile);
            body.addProperty("signature", b64.encodeToString(signed.signature()));
            HttpURLConnection c = connect(url + "/v1/publish");
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            if (code == 200) return remove ? "Removed from the server." : "Published. Others see it within 10 minutes.";
            String why = "";
            try (InputStream error = c.getErrorStream()) {
                if (error != null) why = new String(error.readNBytes(300), StandardCharsets.UTF_8);
            }
            System.err.println("pioneers_utility: sync publish refused (" + code + ") for " + name + ": " + why);
            return "Refused (" + code + ") " + why;
        } catch (IOException | RuntimeException e) {
            System.err.println("pioneers_utility: sync publish failed: " + e);
            return "Could not reach the server: " + e.getMessage();
        }
    }
}
