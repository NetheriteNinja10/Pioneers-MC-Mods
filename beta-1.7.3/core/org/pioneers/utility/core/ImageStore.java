package org.pioneers.utility.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The user's own pictures as textures, loaded once and kept until forgotten. Render thread only. */
public final class ImageStore {
    public record Loaded(Images.Animation animation, List<String> textures) {
        /** the texture to draw now */
        public String frame(boolean animate) {
            return textures.get(animate && textures.size() > 1 ? animation.frameAt(System.currentTimeMillis()) : 0);
        }

        public float aspect() {
            return animation.height() / (float) animation.width();
        }
    }

    private static final Map<String, Loaded> CACHE = new HashMap<>();
    private static Game game;
    private static int next;

    private ImageStore() {
    }

    static void init(Game host) {
        game = host;
    }

    public static boolean isImage(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".gif");
    }

    /** A picture from one of our folders, no side longer than maxSide; null when it is missing or unreadable. */
    public static Loaded get(String folder, String name, int maxSide) {
        Path file = Config.file(folder, name);
        if (file == null) return null;
        return get(folder + "/" + name + "@" + maxSide, file, maxSide);
    }

    static Loaded get(String key, Path file, int maxSide) {
        if (CACHE.containsKey(key)) return CACHE.get(key);
        Loaded loaded = null;
        try {
            if (Files.isRegularFile(file)) loaded = register(Images.load(file, maxSide, 200, 24_000_000L));
        } catch (IOException | RuntimeException e) {
            System.err.println("pioneers_utility: cannot load " + file + ": " + e);
        }
        // a failure is remembered too, so a bad file is not read again every frame
        CACHE.put(key, loaded);
        return loaded;
    }

    static Loaded register(Images.Animation animation) {
        List<String> textures = new ArrayList<>();
        int set = next++;
        for (int i = 0; i < animation.frames().size(); i++) {
            textures.add(game.texture("user/" + set + "_" + i, animation.width(), animation.height(),
                    animation.frames().get(i).argb()));
        }
        return new Loaded(animation, textures);
    }

    static void release(Loaded loaded) {
        if (loaded != null) loaded.textures().forEach(game::dropTexture);
    }

    /** Drops every cached picture, so changed files are read again. */
    public static void clear() {
        CACHE.values().forEach(ImageStore::release);
        CACHE.clear();
    }
}
