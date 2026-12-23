package org.pioneers.beta.avatar;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** One loaded avatar: its models, what the script has hidden of the game's own player, and the script's sources. */
final class Avatar {
    /** vanilla_model's names, and what each one is made of */
    private static final Map<String, List<String>> VANILLA = new HashMap<>();

    static {
        List<String> inner = List.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg", "ears");
        List<String> outer = List.of("hat", "jacket", "right_sleeve", "left_sleeve", "right_pants", "left_pants");
        List<String> armor = List.of("helmet", "chestplate", "leggings", "boots");
        List<String> player = new ArrayList<>(inner);
        player.addAll(outer);
        List<String> all = new ArrayList<>(player);
        all.addAll(armor);
        all.add("cape");
        all.add("held_items");
        VANILLA.put("ALL", all);
        VANILLA.put("PLAYER", player);
        VANILLA.put("INNER_LAYER", inner);
        VANILLA.put("OUTER_LAYER", outer);
        VANILLA.put("ARMOR", armor);
        for (String one : all) VANILLA.put(one.toUpperCase(java.util.Locale.ROOT), List.of(one));
        VANILLA.put("HELD_ITEM", List.of("held_items"));
        VANILLA.put("RIGHT_ITEM", List.of("held_items"));
    }

    private static final long MOST_SCRIPT = 1_000_000;

    final String name;
    final Part root;
    final List<BbModel.Texture> textures = new ArrayList<>();
    /** for each part, where its model's textures start in the list above */
    final Map<Part, Integer> textureBase = new HashMap<>();
    final List<Anim> animations = new ArrayList<>();
    final List<String> animationModels = new ArrayList<>();
    final Map<Integer, Part> parts = new HashMap<>();
    final Map<String, String> sources = new LinkedHashMap<>();
    final List<String> autoScripts = new ArrayList<>();
    final Set<String> hidden = new HashSet<>();

    private Avatar(String name) {
        this.name = name;
        root = new Part(0, "models");
    }

    boolean hides(String piece) {
        return hidden.contains(piece);
    }

    void vanilla(String key, boolean visible) {
        List<String> pieces = VANILLA.get(key.toUpperCase(java.util.Locale.ROOT));
        if (pieces == null) return;
        if (visible) pieces.forEach(hidden::remove);
        else hidden.addAll(pieces);
    }

    boolean vanillaShown(String key) {
        List<String> pieces = VANILLA.get(key.toUpperCase(java.util.Locale.ROOT));
        return pieces == null || pieces.stream().noneMatch(hidden::contains);
    }

    static Avatar load(Path folder) throws IOException {
        Avatar avatar = new Avatar(folder.getFileName().toString());
        Path root = folder.toRealPath();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(folder, 5)) {
            files = walk.filter(Files::isRegularFile).sorted().limit(500).toList();
        }
        JsonObject info = info(folder.resolve("avatar.json"));
        int id = 1;
        List<Part> allModels = new ArrayList<>();
        for (Path file : files) {
            if (!file.toRealPath().startsWith(root)) continue; // no links that lead out of the folder
            String relative = folder.relativize(file).toString().replace('\\', '/');
            if (relative.endsWith(".lua")) {
                if (Files.size(file) > MOST_SCRIPT) throw new IOException(relative + " is too large");
                avatar.sources.put(relative.substring(0, relative.length() - 4), Files.readString(file, StandardCharsets.UTF_8));
            } else if (relative.endsWith(".bbmodel")) {
                String path = relative.substring(0, relative.length() - 8);
                String[] names = path.split("/");
                Part parent = avatar.root;
                for (int i = 0; i < names.length - 1; i++) parent = child(avatar, parent, names[i], id++);
                BbModel model = BbModel.read(file, names[names.length - 1], id);
                id = model.end();
                parent.children.add(model.root);
                avatar.index(model.root, avatar.textures.size());
                avatar.textures.addAll(model.textures);
                for (Anim anim : model.animations) {
                    avatar.animations.add(anim);
                    avatar.animationModels.add(path.replace('/', '.'));
                }
                if (avatar.textures.size() > 64 || avatar.parts.size() > 4000) throw new IOException("the avatar is too large");
                allModels.add(model.root);
            }
        }
        if (allModels.isEmpty() && avatar.sources.isEmpty()) throw new IOException("there is no model or script in it");
        if (info != null && info.has("autoScripts") && info.get("autoScripts").isJsonArray()) {
            for (JsonElement e : info.getAsJsonArray("autoScripts")) {
                String script = e.getAsString().replace('.', '/');
                if (script.endsWith("/lua")) script = script.substring(0, script.length() - 4);
                avatar.autoScripts.add(script);
            }
        }
        if (info != null && info.has("autoAnims") && info.get("autoAnims").isJsonArray()) {
            for (JsonElement e : info.getAsJsonArray("autoAnims")) {
                String wanted = e.getAsString();
                for (int i = 0; i < avatar.animations.size(); i++) {
                    if (wanted.equals(avatar.animationModels.get(i) + "." + avatar.animations.get(i).name)) {
                        avatar.animations.get(i).play();
                    }
                }
            }
        }
        return avatar;
    }

    private static Part child(Avatar avatar, Part parent, String name, int id) {
        for (Part part : parent.children) if (part.name.equals(name)) return part;
        Part made = new Part(id, name);
        made.type = Part.Type.NONE;
        parent.children.add(made);
        avatar.parts.put(id, made);
        return made;
    }

    private void index(Part part, int base) {
        parts.put(part.id, part);
        textureBase.put(part, base);
        for (Part child : part.children) index(child, base);
    }

    private static JsonObject info(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try {
            String text = Files.readString(file);
            return text.isBlank() ? null : JsonParser.parseString(text).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
