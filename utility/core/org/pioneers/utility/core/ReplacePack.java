package org.pioneers.utility.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Turns loose files in config/pioneers_utility/replace/ into a resource pack. A file is matched to a vanilla asset by
 * the end of its path: "diamond_sword.png", "item/diamond_sword.png" and
 * "assets/minecraft/textures/item/diamond_sword.png" all work.
 */
public final class ReplacePack {
    public static final String NAME = "PioneersReplacements";

    public record Result(int files, boolean changed, List<String> unmatched) {
    }

    private ReplacePack() {
    }

    /** vanilla: asset paths such as "textures/item/apple.png" and "sounds/random/pop.ogg" (minecraft namespace). */
    public static Result build(Path source, Path resourcePacks, int packFormat, Collection<String> vanilla)
            throws IOException {
        Files.createDirectories(source);
        Path readme = source.resolve("README.txt");
        if (!Files.exists(readme)) {
            Files.writeString(readme, """
                    Drop .png textures and .ogg sounds here, then press "Rebuild pack now" or restart the game.
                    Name a file like the one it replaces (diamond_sword.png, levelup.ogg). When several assets share a
                    name, add folders: item/apple.png, entity/experience_orb.png, random/levelup.ogg.
                    Sounds must be Ogg Vorbis; Minecraft cannot play wav or mp3.
                    """);
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(source)) {
            files = walk.filter(Files::isRegularFile).filter(p -> {
                String n = p.getFileName().toString().toLowerCase();
                return n.endsWith(".png") || n.endsWith(".ogg") || n.endsWith(".png.mcmeta");
            }).sorted().toList();
        }
        Path pack = resourcePacks.resolve(NAME);
        StringBuilder stamp = new StringBuilder().append(packFormat).append('\n');
        for (Path f : files) {
            stamp.append(source.relativize(f)).append(' ').append(Files.size(f)).append(' ')
                    .append(Files.getLastModifiedTime(f).toMillis()).append('\n');
        }
        Path stampFile = pack.resolve("stamp.txt");
        if (Files.exists(stampFile) && Files.readString(stampFile).equals(stamp.toString())) {
            return new Result(files.size(), false, List.of());
        }
        boolean existed = Files.exists(pack);
        delete(pack);
        if (files.isEmpty()) return new Result(0, existed, List.of());
        List<String> unmatched = new ArrayList<>();
        int copied = 0;
        for (Path f : files) {
            String rel = source.relativize(f).toString().replace('\\', '/').toLowerCase();
            String target = match(rel, vanilla);
            if (target == null) {
                unmatched.add(rel);
                continue;
            }
            Path out = pack.resolve("assets/minecraft/" + target);
            Files.createDirectories(out.getParent());
            Files.copy(f, out, StandardCopyOption.REPLACE_EXISTING);
            copied++;
        }
        Files.createDirectories(pack);
        Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":" + packFormat
                + ",\"min_format\":" + packFormat + ",\"max_format\":" + packFormat
                + ",\"description\":\"Built by Pioneers Utility from its replace folder\"}}");
        Files.writeString(stampFile, stamp.toString());
        return new Result(copied, true, unmatched);
    }

    static String match(String rel, Collection<String> vanilla) {
        String suffix = rel.replaceFirst("^assets/minecraft/", "");
        boolean meta = suffix.endsWith(".mcmeta");
        if (meta) suffix = suffix.substring(0, suffix.length() - 7);
        String best = null;
        for (String asset : vanilla) {
            if (asset.equals(suffix) || asset.endsWith("/" + suffix)) {
                if (best == null || rank(asset) < rank(best) || rank(asset) == rank(best) && asset.compareTo(best) < 0) {
                    best = asset;
                }
            }
        }
        return best == null ? null : meta ? best + ".mcmeta" : best;
    }

    /** items win over blocks, blocks over the rest, then the shallower path */
    private static int rank(String asset) {
        int kind = asset.startsWith("textures/item/") ? 0 : asset.startsWith("textures/block/") ? 1 : 2;
        return kind * 100 + (int) asset.chars().filter(c -> c == '/').count();
    }

    private static void delete(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }
}
