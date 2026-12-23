package org.pioneers.beta.client;

import java.awt.Desktop;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;
import org.pioneers.beta.Beta;
import org.pioneers.beta.account.Account;
import org.pioneers.utility.core.ComponentsApi;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Game;
import org.pioneers.utility.core.UiView;

/** What the shared code asks of the game, answered by beta 1.7.3. */
public final class BetaGame implements Game {
    private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>();

    private static Minecraft mc() {
        return Beta.minecraft();
    }

    public void runTasks() {
        Runnable task;
        while ((task = tasks.poll()) != null) task.run();
    }

    private static Stack stack(ItemStack item) {
        if (item == null || item.count <= 0) return Stack.EMPTY;
        int max = item.getMaxDamage();
        return new Stack(item, Ids.of(item.itemId), Ids.name(item), item.count, max > 0 ? item.getDamage2() : 0, max, 0xFFFFFF);
    }

    @Override
    public List<MenuItem> menuItems() {
        return List.of();
    }

    @Override
    public List<Stack> armour() {
        if (mc().player == null) return List.of(Stack.EMPTY, Stack.EMPTY, Stack.EMPTY, Stack.EMPTY);
        ItemStack[] armour = mc().player.inventory.armor;
        return List.of(stack(armour[3]), stack(armour[2]), stack(armour[1]), stack(armour[0]));
    }

    @Override
    public Stack mainHand() {
        return mc().player == null ? Stack.EMPTY : stack(mc().player.inventory.getSelectedItem());
    }

    @Override
    public Stack offHand() {
        return Stack.EMPTY;
    }

    @Override
    public List<Stack> inventory() {
        return slots(9, 36);
    }

    @Override
    public List<Stack> carried() {
        return slots(0, 36);
    }

    private List<Stack> slots(int from, int to) {
        List<Stack> out = new ArrayList<>(to - from);
        for (int i = from; i < to; i++) out.add(mc().player == null ? Stack.EMPTY : stack(mc().player.inventory.main[i]));
        return out;
    }

    @Override
    public List<Effect> effects() {
        return List.of();
    }

    @Override
    public float attackStrength() {
        return 1;
    }

    @Override
    public boolean entityInReach() {
        return mc().crosshairTarget != null && mc().crosshairTarget.entity != null;
    }

    @Override
    public boolean itemExists(String id) {
        return Ids.number(id) > 0;
    }

    @Override
    public Set<String> itemIds() {
        return Ids.all();
    }

    @Override
    public Stack stackOf(String id) {
        int number = Ids.number(id);
        return number > 0 ? stack(new ItemStack(number, 1, 0)) : Stack.EMPTY;
    }

    @Override
    public List<String> bannerFrames() {
        return List.of();
    }

    @Override
    public int[] bannerSize() {
        return new int[]{0, 0};
    }

    @Override
    public void reloadBanner() {
    }

    @Override
    public void openFolder(Path folder) {
        try {
            Files.createDirectories(folder);
            // Desktop needs a toolkit; Explorer does the same without one
            if (System.getProperty("os.name").startsWith("Windows")) new ProcessBuilder("explorer.exe", folder.toString()).start();
            else Desktop.getDesktop().open(folder.toFile());
        } catch (IOException | RuntimeException e) {
            Beta.LOGGER.warn("cannot open {}: {}", folder, e.toString());
        }
    }

    @Override
    public void rebuildReplacements() {
        // beta has texture packs of its own
    }

    @Override
    public void open(UiView view) {
        mc().setScreen(new ViewScreen(view, mc().currentScreen));
    }

    @Override
    public void back() {
        if (mc().currentScreen instanceof ViewScreen screen) screen.close();
        else mc().setScreen(null);
    }

    @Override
    public String texture(String name, int width, int height, int[] argb) {
        return Textures.put(name, width, height, argb);
    }

    @Override
    public void dropTexture(String texture) {
        Textures.drop(texture);
    }

    @Override
    public String resourceText(String id) {
        int colon = id.indexOf(':');
        String path = "/assets/" + (colon < 0 ? "minecraft" : id.substring(0, colon)) + "/" + id.substring(colon + 1);
        try (InputStream in = BetaGame.class.getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public Set<String> soundIds() {
        return SoundIds.ALL;
    }

    @Override
    public void playSound(String id) {
        mc().soundManager.playSound(id, 1, 1);
    }

    @Override
    public Where where() {
        PlayerEntity player = mc().player;
        if (player == null || mc().world == null) return null;
        String dimension = mc().world.dimension.id == -1 ? "minecraft:the_nether" : "minecraft:overworld";
        return new Where(player.x, player.y, player.z, dimension);
    }

    @Override
    public String playerName() {
        return Account.current().name();
    }

    @Override
    public String playerId() {
        return Account.current().id();
    }

    @Override
    public Signed sign(byte[] message) throws IOException {
        throw new IOException("beta 1.7.3 has no chat keys");
    }

    @Override
    public String lore(Object stack) {
        return "";
    }

    @Override
    public String nameOf(String uuid) {
        return Account.current().id().equals(uuid) ? Account.current().name() : null;
    }

    @Override
    public boolean chatOpen() {
        return mc().currentScreen instanceof ChatScreen;
    }

    @Override
    public void sendChat(String text) {
        if (mc().player != null) mc().player.sendChatMessage(text);
    }

    @Override
    public String keyName(String key) {
        return Keybinds.label(key);
    }

    @Override
    public String keyUse(String key) {
        for (var binding : mc().options.allKeys) {
            if (Keybinds.keyboard(binding.code).equals(key)) return binding.translationKey.replace("key.", "");
        }
        return null;
    }

    @Override
    public float reach() {
        return 3;
    }

    @Override
    public float spearReach() {
        return 0;
    }

    @Override
    public boolean ambient(Object effect) {
        return false;
    }

    @Override
    public int modifiers() {
        int out = 0;
        if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) out |= 1;
        if (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)) out |= 2;
        return out;
    }

    @Override
    public String clipboard() {
        String text = Screen.getClipboard();
        return text == null ? "" : text;
    }

    @Override
    public void clipboard(String text) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
        } catch (RuntimeException e) {
            Beta.LOGGER.warn("cannot copy: {}", e.toString());
        }
    }

    @Override
    public ComponentsApi components() {
        return null; // beta items have no data components, and nothing here offers to edit them
    }

    @Override
    public List<Other> players() {
        List<Other> out = new ArrayList<>();
        if (mc().world == null) return out;
        for (Object o : mc().world.players) {
            PlayerEntity player = (PlayerEntity) o;
            if (player != mc().player) out.add(new Other(player.name, player.name));
        }
        return out;
    }

    @Override
    public void runOnMain(Runnable task) {
        tasks.add(task);
    }

    @Override
    public float yaw() {
        return mc().player == null ? 0 : mc().player.yaw;
    }

    @Override
    public void capturePanorama(Path directory, float yaw, int size) {
    }

    @Override
    public void playWarning() {
        mc().soundManager.playSound("random.click", 1, 0.6f);
    }

    @Override
    public float health() {
        return mc().player == null ? 20 : mc().player.health;
    }

    @Override
    public int healingPotions() {
        return 0;
    }

    @Override
    public Set<String> particleIds() {
        return Particles.IDS.keySet();
    }

    @Override
    public void particle(String id, double x, double y, double z, double vx, double vy, double vz, int argb, int argb2, float size) {
        Particles.spawn(id, x, y, z, vx, vy, vz, argb);
    }

    @Override
    public void preview(Config.Emitter emitter) {
        Particles.preview(this, emitter);
    }
}
