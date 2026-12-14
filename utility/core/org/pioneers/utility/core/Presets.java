package org.pioneers.utility.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Whole setups saved as one .zip file: the settings and the pictures they use. */
public final class Presets {
    public static final String FOLDER = "presets";
    /** what a preset may write, relative to the config folder; names cannot start with a dot or leave their folder */
    private static final Pattern FILE = Pattern.compile(
            "(banners|images|crosshairs|backgrounds|tooltips)/[^./\\\\:][^/\\\\:]*|panoramas/[^./\\\\:][^/\\\\:]*/panorama_[0-5]\\.png");
    private static final long MOST_BYTES = 128L << 20;

    private Presets() {
    }

    public static final List<String> BUILT_IN = List.of("Defaults", "PvP", "Mace and spear", "Clean screen");

    public static List<String> saved() {
        try (Stream<Path> files = Files.list(Config.dir.resolve(FOLDER))) {
            return files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".zip"))
                    .map(n -> n.substring(0, n.length() - 4)).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    public static String clean(String name) {
        String out = name.replaceAll("[^A-Za-z0-9 _()-]", "").trim();
        return out.length() > 40 ? out.substring(0, 40).trim() : out;
    }

    private static Path zip(String name) throws IOException {
        Path folder = Config.dir.resolve(FOLDER);
        Files.createDirectories(folder);
        return folder.resolve(name + ".zip");
    }

    /** the files the settings refer to, by their path inside a preset */
    private static Map<String, Path> used(Config.Data d) {
        Map<String, Path> out = new LinkedHashMap<>();
        add(out, "banners", d.banner.file);
        add(out, "crosshairs", d.crosshair.imageFile);
        add(out, "backgrounds", d.background.file);
        for (Config.HudImage image : d.images) add(out, "images", image.file);
        add(out, "tooltips", d.tooltips.style.picture);
        for (Config.ItemRule rule : d.rules) {
            if (rule.tooltip != null) add(out, "tooltips", rule.tooltip.picture);
        }
        Path panorama = Config.file("panoramas", d.background.panorama);
        for (int i = 0; panorama != null && i < 6; i++) {
            Path face = panorama.resolve("panorama_" + i + ".png");
            if (Files.isRegularFile(face)) out.put("panoramas/" + d.background.panorama + "/panorama_" + i + ".png", face);
        }
        return out;
    }

    private static void add(Map<String, Path> out, String folder, String name) {
        Path file = Config.file(folder, name);
        if (file != null && Files.isRegularFile(file)) out.put(folder + "/" + name, file);
    }

    public static void save(String name) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip(name)))) {
            out.putNextEntry(new ZipEntry("config.json"));
            // macros stay out: a shared preset must not give away what they say, such as a login password
            Config.Data shared = Config.GSON.fromJson(Config.GSON.toJson(Config.data), Config.Data.class);
            shared.macros = new ArrayList<>();
            out.write(Config.GSON.toJson(shared).getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, Path> file : used(Config.data).entrySet()) {
                out.putNextEntry(new ZipEntry(file.getKey()));
                Files.copy(file.getValue(), out);
            }
        }
    }

    public static void load(String name) throws IOException {
        Config.Data read = null;
        Map<String, byte[]> files = new LinkedHashMap<>();
        long total = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip(name)))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                boolean settings = e.getName().equals("config.json");
                if (!settings && !FILE.matcher(e.getName()).matches()) continue;
                byte[] bytes = limited(in, MOST_BYTES - total);
                total += bytes.length;
                if (settings) {
                    try {
                        read = Config.GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), Config.Data.class);
                    } catch (RuntimeException bad) {
                        throw new IOException("not a preset", bad);
                    }
                } else {
                    files.put(e.getName(), bytes);
                }
            }
        }
        if (read == null) throw new IOException("not a preset");
        try {
            Config.Data next = Config.upgrade(read);
            Map<String, String> names = unpack(files);
            next.banner.file = names.getOrDefault("banners/" + next.banner.file, next.banner.file);
            next.crosshair.imageFile = names.getOrDefault("crosshairs/" + next.crosshair.imageFile, next.crosshair.imageFile);
            next.background.file = names.getOrDefault("backgrounds/" + next.background.file, next.background.file);
            next.background.panorama = names.getOrDefault("panoramas/" + next.background.panorama, next.background.panorama);
            for (Config.HudImage image : next.images) {
                image.file = names.getOrDefault("images/" + image.file, image.file);
            }
            next.tooltips.style.picture = names.getOrDefault("tooltips/" + next.tooltips.style.picture, next.tooltips.style.picture);
            for (Config.ItemRule rule : next.rules) {
                if (rule.tooltip != null) rule.tooltip.picture = names.getOrDefault("tooltips/" + rule.tooltip.picture, rule.tooltip.picture);
            }
            apply(next);
        } catch (RuntimeException bad) {
            throw new IOException("not a preset", bad);
        }
    }

    /**
     * Writes a preset's pictures. One of the user's own files is never replaced by a different one of the same name:
     * the preset's goes beside it under a new name. Returns "folder/name" to the name used.
     */
    private static Map<String, String> unpack(Map<String, byte[]> files) throws IOException {
        Map<String, String> names = new HashMap<>();
        for (String entry : files.keySet()) {
            String[] parts = entry.split("/"); // folder, name, and for a panorama the face
            String unit = parts[0] + "/" + parts[1];
            if (names.containsKey(unit)) continue;
            int dot = parts.length == 2 ? parts[1].lastIndexOf('.') : -1;
            String stem = dot < 0 ? parts[1] : parts[1].substring(0, dot), ending = dot < 0 ? "" : parts[1].substring(dot);
            String use = parts[1];
            for (int n = 2; taken(files, unit, Config.dir.resolve(parts[0]).resolve(use)); n++) {
                use = stem + " (" + n + ")" + ending;
            }
            names.put(unit, use);
        }
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            String[] parts = file.getKey().split("/");
            Path to = Config.dir.resolve(parts[0]).resolve(names.get(parts[0] + "/" + parts[1]));
            if (parts.length == 3) to = to.resolve(parts[2]);
            Files.createDirectories(to.getParent());
            Files.write(to, file.getValue());
        }
        return names;
    }

    /** whether writing this picture (or panorama) there would change a file that exists */
    private static boolean taken(Map<String, byte[]> files, String unit, Path at) throws IOException {
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            String[] parts = file.getKey().split("/");
            if (!unit.equals(parts[0] + "/" + parts[1])) continue;
            Path to = parts.length == 3 ? at.resolve(parts[2]) : at;
            if (Files.exists(to) && !Arrays.equals(Files.readAllBytes(to), file.getValue())) return true;
        }
        return false;
    }

    private static byte[] limited(InputStream in, long most) throws IOException {
        byte[] bytes = in.readNBytes((int) Math.min(most + 1, 32L << 20));
        if (bytes.length > most || bytes.length == 32 << 20) throw new IOException("preset is too large");
        return bytes;
    }

    /** Switches to other settings. A preset from someone else never changes what talks to servers. */
    static void apply(Config.Data next) {
        Config.Data now = Config.data;
        next.sync = now.sync;
        next.macros = now.macros; // a preset never brings commands onto the keys
        next.optimizers = now.optimizers;
        next.fixes.rawInput = now.fixes.rawInput;
        Config.data = next;
        Config.save();
        ImageStore.clear();
    }

    public static void builtIn(String name) {
        // all but "Defaults" start from the current setup and change what their name is about
        Config.Data d = name.equals("Defaults") ? new Config.Data()
                : Config.GSON.fromJson(Config.GSON.toJson(Config.data), Config.Data.class);
        switch (name) {
            case "PvP" -> {
                d.reach.enabled = true;
                d.armour.enabled = true;
                d.potions.enabled = true;
                d.warnings.apples = true;
                d.warnings.armour = true;
                d.warnings.healing = true;
                d.warnings.potions = true;
                d.crosshair.enabled = true;
                d.crosshair.thickness = 0.5f;
                d.view.totemAnimation = false;
                d.view.hideFire = false;
                d.view.fireHeight = -0.3f;
                d.view.shieldHeight = -0.2f;
            }
            case "Mace and spear" -> {
                d.velocity.enabled = true;
                d.velocity.mace = true;
                d.velocity.spear = true;
                d.velocity.lightning = true;
                d.velocity.breeze = true;
                d.velocity.spiral = true;
                d.velocity.rings = true;
                d.hits.enabled = true;
                d.hits.shockwave = true;
                d.hits.shards = true;
                d.hits.pillar = true;
                d.chams.enabled = true;
                d.chams.disperse = true;
            }
            case "Clean screen" -> {
                d.reach.enabled = false;
                d.inventory.enabled = false;
                d.armour.enabled = false;
                d.potions.enabled = false;
                d.inputs.enabled = false;
                d.inputs.flushed = false;
                d.warnings.apples = false;
                d.warnings.armour = false;
                d.warnings.healing = false;
                d.warnings.potions = false;
                d.velocity.enabled = false;
                d.hits.enabled = false;
                d.chams.enabled = false;
                d.images.forEach(image -> image.enabled = false);
                d.particles.forEach(emitter -> emitter.enabled = false);
            }
            default -> {
            }
        }
        apply(d);
    }

    public static void delete(String name) throws IOException {
        Files.deleteIfExists(zip(name));
    }

    /** a preset file from someone else */
    public static void add(Path file) throws IOException {
        String name = clean(file.getFileName().toString().replaceFirst("(?i)\\.zip$", ""));
        if (name.isEmpty()) name = "Imported";
        Files.copy(file, zip(name), StandardCopyOption.REPLACE_EXISTING);
    }
}
