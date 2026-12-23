package org.pioneers.beta.skin;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import org.pioneers.beta.Beta;
import org.pioneers.beta.account.Account;
import org.pioneers.beta.account.Mojang;

/** Every player's skin and cape, by name: fetched off the render thread, uploaded on it. */
public final class Skins {
    /** the addresses beta 1.7.3 asks for, which no longer answer */
    public static final String SKIN_PREFIX = "http://s3.amazonaws.com/MinecraftSkins/";
    public static final String CAPE_PREFIX = "http://s3.amazonaws.com/MinecraftCloaks/";

    private static final ExecutorService WORKER = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "pioneers-skins");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, Player> PLAYERS = new ConcurrentHashMap<>();
    private static int defaultTexture = -1;
    private static final long RETRY_NANOS = 60_000_000_000L;

    private static final class Player {
        volatile BufferedImage skin;
        volatile BufferedImage cape;
        volatile boolean slim;
        volatile boolean done;
        volatile long failedAt;
        int skinTexture = -1;
        int capeTexture = -1;
    }

    private Skins() {
    }

    private static Player player(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        Player player = PLAYERS.computeIfAbsent(key, k -> {
            Player created = new Player();
            WORKER.execute(() -> fetch(name, created));
            return created;
        });
        if (player.failedAt != 0 && System.nanoTime() - player.failedAt > RETRY_NANOS) {
            player.failedAt = 0;
            WORKER.execute(() -> fetch(name, player));
        }
        return player;
    }

    private static void fetch(String name, Player into) {
        try {
            Account own = Account.current();
            String uuid = own.real() && own.name().equalsIgnoreCase(name) ? own.uuid() : Mojang.uuidOf(name);
            if (uuid == null) {
                into.done = true;
                return;
            }
            Mojang.Textures textures = Mojang.textures(uuid);
            into.slim = textures.slim();
            if (textures.skin() != null) {
                BufferedImage image = read(Mojang.download(textures.skin()));
                into.skin = image == null ? null : SkinImage.convert(image);
            }
            if (textures.cape() != null) into.cape = capeImage(read(Mojang.download(textures.cape())));
            into.done = true;
            Beta.LOGGER.info("skin of {}: {}{}{}", name, into.skin != null ? "loaded" : "default", into.slim ? ", slim" : "",
                    into.cape != null ? ", with a cape" : "");
        } catch (IOException | RuntimeException e) {
            into.failedAt = System.nanoTime();
            Beta.LOGGER.warn("cannot get the skin of {}: {}", name, e.toString());
        }
    }

    private static BufferedImage read(byte[] png) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    /** the game's cape model is mapped for 64x32 */
    private static BufferedImage capeImage(BufferedImage source) {
        if (source == null) return null;
        BufferedImage out = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(source, 0, 0, null);
        return out;
    }

    public static boolean slim(String name) {
        return player(name).slim;
    }

    /** the texture to draw this player with: their skin once it is here, the default until then */
    public static int skinTexture(String name) {
        Player player = player(name);
        if (player.skinTexture < 0 && player.skin != null) player.skinTexture = upload(player.skin);
        return player.skinTexture >= 0 ? player.skinTexture : defaultTexture();
    }

    /** the player's cape, or -1 */
    public static int capeTexture(String name) {
        Player player = player(name);
        if (player.capeTexture < 0 && player.cape != null) player.capeTexture = upload(player.cape);
        return player.capeTexture;
    }

    private static int upload(BufferedImage image) {
        return Beta.minecraft().textureManager.load(image);
    }

    /** the game's own "char.png", laid out like every other skin here */
    private static int defaultTexture() {
        if (defaultTexture < 0) {
            Minecraft mc = Beta.minecraft();
            BufferedImage image = null;
            try (InputStream in = mc.texturePacks.selected.getResource("/mob/char.png")) {
                if (in != null) image = SkinImage.convert(ImageIO.read(in));
            } catch (IOException e) {
                Beta.LOGGER.warn("cannot read the default skin: {}", e.toString());
            }
            if (image == null) image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            defaultTexture = upload(image);
        }
        return defaultTexture;
    }

    /** another texture pack was chosen: its "char.png" may differ */
    public static void reload() {
        if (defaultTexture >= 0) Beta.minecraft().textureManager.delete(defaultTexture);
        defaultTexture = -1;
    }
}
