package org.pioneers.utility.mc.dev;

import org.pioneers.utility.core.FilesView;
import org.pioneers.utility.core.ImagesView;
import org.pioneers.utility.core.Muffler;
import org.pioneers.utility.core.PlayersView;
import org.pioneers.utility.core.PresetView;
import org.pioneers.utility.core.Presets;
import org.pioneers.utility.core.SoundView;
import org.pioneers.utility.core.ParticleView;
import org.pioneers.utility.core.UiView;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.CropView;
import org.pioneers.utility.core.Fx;
import org.pioneers.utility.core.Hud;
import org.pioneers.utility.core.HudEditorView;
import org.pioneers.utility.core.ItemSizeView;
import org.pioneers.utility.core.MenuView;
import org.pioneers.utility.core.ServerPolicy;
import org.pioneers.utility.mc.OptOut;
import org.pioneers.utility.mc.Ghosts;
import org.pioneers.utility.mc.Utility;
import org.pioneers.utility.mc.ViewScreen;

/**
 * Development only: -Dpioneers.utility.autotest=&lt;script file&gt;. Creates a superflat creative world, then runs the
 * script one line per step (see the files in autotest/).
 */
public final class AutoTest {
    private static final Queue<String> STEPS = new ArrayDeque<>();
    private static boolean active;
    private static boolean created;
    private static int waiting;
    private static String retry;
    private static int hitTries;
    private static int settle;
    private static boolean keepScreen, outside;

    private AutoTest() {
    }

    public static void init() {
        String file = System.getProperty("pioneers.utility.autotest");
        if (file == null) return;
        try {
            for (String line : Files.readAllLines(Path.of(file))) {
                line = line.strip();
                if (!line.isEmpty() && !line.startsWith("#")) STEPS.add(line);
            }
            active = true;
            ServerPlayNetworking.registerGlobalReceiver(OptOut.Ack.TYPE,
                    (payload, context) -> Utility.LOGGER.info("autotest: server received opt_out_ack"));
        } catch (IOException e) {
            Utility.LOGGER.error("autotest: cannot read {}", file, e);
        }
    }

    public static void tick(Minecraft mc) {
        if (!active) return;
        mc.options.pauseOnLostFocus = false;
        if ("outside".equals(STEPS.peek()) && mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null) {
            STEPS.poll();
            outside = true;
        }
        if (!outside && (mc.level == null || mc.player == null)) {
            if (!created && mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null) {
                created = true;
                create(mc);
            }
            return;
        }
        if (!outside && mc.gui.screen() != null && !keepScreen) mc.gui.setScreen(null);
        if (settle < 120) {
            settle++;
            return;
        }
        if (waiting > 0) {
            waiting--;
            return;
        }
        String step = retry != null ? retry : STEPS.poll();
        retry = null;
        if (step == null) return;
        if (!step.equals("hit")) Utility.LOGGER.info("autotest: {}", step);
        try {
            run(mc, step);
        } catch (Exception e) {
            Utility.LOGGER.error("autotest: step failed: {}", step, e);
        }
    }

    private static UiView view;

    private static void run(Minecraft mc, String step) throws Exception {
        String[] parts = step.split("\\s+");
        if (step.startsWith("/")) {
            mc.player.connection.sendCommand(step.substring(1));
            return;
        }
        switch (parts[0]) {
            case "wait" -> waiting = Integer.parseInt(parts[1]);
            case "shot" -> Screenshot.grab(mc.gameDirectory, parts[1] + ".png", mc.gameRenderer.mainRenderTarget(), 1,
                    msg -> Utility.LOGGER.info("autotest: {}", msg.getString()));
            case "set" -> set(parts[1], parts[2]);
            case "friend" -> friend(mc);
            // groupstyle name: the group (made when it is not there) gets its own border, tooltip and size
            case "groupstyle" -> {
                Config.ItemGroup g = group(parts[1]);
                Config.BorderStyle b = org.pioneers.utility.core.ItemGroups.borderRule(g).border;
                b.colourFrom = Config.ColourFrom.CUSTOM;
                b.colour = 0xFFFF4040;
                b.fill = 0.35f;
                Config.TooltipStyle t = org.pioneers.utility.core.ItemGroups.tooltipRule(g).tooltip;
                t.frame = Config.TooltipFrame.GLOW;
                t.colourFrom = Config.ColourFrom.CUSTOM;
                t.colour = 0xFFFF4040;
                t.subtitle = "Part of the " + g.name + " group";
                Config.data.view.sizes.put(org.pioneers.utility.core.ItemGroups.KEY + g.name, 1.6f);
            }
            // the key binding actions, fake voice packets, and typing into the open screen
            case "action" -> org.pioneers.utility.core.Keys.pressed(Utility.GAME, org.pioneers.utility.core.Keys.Action.valueOf(parts[1]));
            case "speak" -> {
                short[] audio = new short[960];
                for (int i = 0; i < audio.length; i++) audio[i] = (short) ((Math.sin(i * 0.035) + 0.6 * Math.sin(i * 0.11)) * 5500);
                org.pioneers.utility.core.Voice.heard(mc.player.getUUID(), false, 4, audio);
            }
            // macro key.name words: a chat macro; keyevent key.name down|up: as the keyboard reports it in play
            case "macro" -> {
                Config.Macro m = new Config.Macro();
                m.key = parts[1];
                m.text = step.split("\\s+", 3)[2];
                Config.data.macros.add(m);
            }
            case "keyevent" -> KeyMapping.set(InputConstants.getKey(parts[1]), parts[2].equals("down"));
            case "screenkey" -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(InputConstants.getKey(parts[1]).getValue(), 0, 0, false));
            case "macros" -> {
                keepScreen = true;
                var macros = new org.pioneers.utility.core.MacrosView(Utility.GAME);
                view = macros;
                mc.gui.setScreen(new ViewScreen(macros, null));
            }
            case "macrolist" -> Config.data.macros.forEach(m -> Utility.LOGGER.info("autotest: macro [{}] [{}] {}", m.key, m.text, m.enabled ? "on" : "off"));
            case "vclick" -> {
                if (view != null) view.click(Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), 0);
            }
            case "templates" -> {
                var api = Utility.GAME.components();
                api.templates().forEach((type, value) -> {
                    String wrong = api.check(type, value);
                    if (wrong != null) Utility.LOGGER.info("autotest: template {} is wrong: {}", type, wrong);
                });
                Utility.LOGGER.info("autotest: {} templates, {} component types, {} registries", api.templates().size(),
                        api.types().size(), api.registries().size());
            }
            case "held" -> Utility.GAME.components().held().forEach(h -> Utility.LOGGER.info("autotest: held {} {} {}",
                    h.id(), h.fromItem(), h.value()));
            case "groupadd" -> group(parts[1]).items.add(parts[2]);
            case "grouptrim" -> {
                Config.ItemGroup g = group(parts[1]);
                g.trim.enabled = true;
                g.trim.colour = 0xFF000000 | Integer.parseInt(parts[2], 16);
            }
            case "groupshades" -> {
                Config.ItemGroup g = group(parts[1]);
                g.trim.enabled = true;
                g.trim.perShade = true;
                for (int i = 0; i < 8; i++) {
                    try {
                        g.trim.getClass().getField("shade" + (i + 1)).setInt(g.trim, 0xFF000000 | Integer.parseInt(parts[2 + i], 16));
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
            case "groupaura" -> {
                Config.ItemGroup g = group(parts[1]);
                g.trim.aura = true;
                if (parts.length > 2) g.trim.auraColour = 0xFF000000 | Integer.parseInt(parts[2], 16);
            }
            case "hover" -> hover(mc, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            case "size" -> Config.data.view.sizes.put(parts[1], Float.parseFloat(parts[2]));
            case "clear" -> {
                mc.gui.hud.getChat().clearMessages(true);
                mc.gui.toastManager().clear();
            }
            case "banner" -> Utility.GAME.reloadBanner();
            case "hit" -> {
                // wait until the crosshair is on an entity, then attack it
                if (mc.hitResult != null && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY
                        || ++hitTries > 100) {
                    Utility.LOGGER.info("autotest: attacking after {} ticks, speed {}", hitTries,
                            org.pioneers.utility.mc.Tracker.speed(mc.player));
                    hitTries = 0;
                    KeyMapping.click(InputConstants.getKey(mc.options.keyAttack.saveString()));
                } else {
                    retry = step;
                }
            }
            case "status" -> Utility.LOGGER.info("autotest: crystals={} shots={} rawInput={} eating={} fx={}",
                    org.pioneers.utility.mc.Optimizers.crystals, org.pioneers.utility.mc.Optimizers.shots,
                    org.pioneers.utility.core.RawInput.active(), mc.player.getUseItemRemainingTicks(), Fx.count());
            case "look" -> {
                mc.player.setYRot(Float.parseFloat(parts[1]));
                mc.player.setXRot(Float.parseFloat(parts[2]));
            }
            case "camera" -> mc.options.setCameraType(CameraType.valueOf(parts[1]));
            case "key" -> {
                KeyMapping key = switch (parts[1]) {
                    case "list" -> mc.options.keyPlayerList;
                    case "attack" -> mc.options.keyAttack;
                    case "use" -> mc.options.keyUse;
                    case "jump" -> mc.options.keyJump;
                    case "forward" -> mc.options.keyUp;
                    default -> mc.options.keyShift;
                };
                InputConstants.Key bound = InputConstants.getKey(key.saveString());
                if (parts[2].equals("click")) {
                    KeyMapping.set(bound, true);
                    KeyMapping.click(bound);
                    KeyMapping.set(bound, false);
                } else {
                    KeyMapping.set(bound, parts[2].equals("down"));
                    if (parts[2].equals("down")) KeyMapping.click(bound);
                }
            }
            case "screen" -> {
                keepScreen = !parts[1].equals("close");
                mc.gui.setScreen(switch (parts[1]) {
                    case "pause" -> new PauseScreen(true);
                    case "menu" -> {
                        MenuView menu = new MenuView(Utility.GAME);
                        view = menu;
                        menu.show(parts.length > 2 ? Integer.parseInt(parts[2]) : 0);
                        yield new ViewScreen(menu, null);
                    }
                    case "style" -> new ViewScreen(view = switch (parts[2]) {
                        case "borders" -> new org.pioneers.utility.core.StyleView(Utility.GAME, "Global border style",
                                Config.data.borders.style, null);
                        case "egg" -> new org.pioneers.utility.core.StyleView(Utility.GAME, "minecraft:dragon_egg",
                                Config.data.rules.get(0).tooltip, Config.data.rules.get(0));
                        default -> new org.pioneers.utility.core.StyleView(Utility.GAME, "Global tooltip style",
                                Config.data.tooltips.style, null);
                    }, null);
                    case "rules" -> new ViewScreen(view = new org.pioneers.utility.core.RulesView(Utility.GAME), null);
                    case "components" -> new ViewScreen(view = new org.pioneers.utility.core.ComponentsView(Utility.GAME), null);
                    case "particles" -> new ViewScreen(view = new ParticleView(Utility.GAME,
                            Config.Trigger.valueOf(parts[2])), null);
                    case "hud" -> new ViewScreen(new HudEditorView(), null);
                    case "groups" -> new ViewScreen(view = new org.pioneers.utility.core.GroupsView(Utility.GAME), null);
                    case "groupitems" -> new ViewScreen(view = new org.pioneers.utility.core.GroupItemsView(Utility.GAME,
                            group(parts[2])), null);
                    case "sizes" -> new ViewScreen(new ItemSizeView(Utility.GAME), null);
                    case "crop" -> new ViewScreen(new CropView(Utility.GAME), null);
                    case "title" -> new TitleScreen();
                    case "inventory" -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
                    case "layout" -> new ViewScreen(view = new org.pioneers.utility.core.MenuLayoutView(Utility.GAME), null);
                    case "servers" -> new ViewScreen(view = new org.pioneers.utility.core.ServersView(Utility.GAME), null);
                    case "images" -> new ViewScreen(view = new ImagesView(Utility.GAME), null);
                    case "presets" -> new ViewScreen(view = new PresetView(Utility.GAME), null);
                    case "sounds" -> new ViewScreen(view = new SoundView(Utility.GAME), null);
                    case "players" -> new ViewScreen(view = new PlayersView(Utility.GAME), null);
                    case "backgrounds" -> new ViewScreen(view = new FilesView(Utility.GAME, "Menu background",
                            "backgrounds", false, () -> Config.data.background.file,
                            name -> Config.data.background.file = name), null);
                    default -> null;
                });
            }
            case "report" -> Utility.LOGGER.info(
                    "autotest: reach={} fx={} ghosts={} using={} mainHand={} charged={} health={} fps={} packs={}",
                    Hud.lastReach(), Fx.count(), Ghosts.count(), mc.player.isUsingItem(), mc.player.getMainHandItem(),
                    mc.player.getMainHandItem().get(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES),
                    mc.player.getHealth(), mc.getFps(), mc.getResourcePackRepository().getSelectedIds());
            // the integrated server asks for the opt-out over the real channel
            case "optout" -> mc.getSingleplayerServer().execute(() -> {
                var player = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);
                Utility.LOGGER.info("autotest: client announced opt_out={}",
                        ServerPlayNetworking.canSend(player, OptOut.Disable.TYPE));
                ServerPlayNetworking.send(player, OptOut.Disable.INSTANCE);
            });
            case "policy" -> Utility.LOGGER.info("autotest: crystalOptOut={}", ServerPolicy.crystalOptOut);
            case "relog" -> {
                created = false;
                settle = 0;
                mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("relog"));
            }
            // drive the open menu: coordinates are scaled GUI pixels
            case "click" -> {
                view.click(Float.parseFloat(parts[1]), Float.parseFloat(parts[2]),
                        parts.length > 3 ? Integer.parseInt(parts[3]) : 0);
                view.release(Float.parseFloat(parts[1]), Float.parseFloat(parts[2]));
            }
            case "type" -> parts[1].chars().forEach(ch -> view.typed((char) ch));
            case "press" -> view.key(Integer.parseInt(parts[1]));
            // emitter HIT|VELOCITY particle shape motion count
            case "emitter" -> {
                Config.Emitter e = new Config.Emitter();
                e.trigger = Config.Trigger.valueOf(parts[1]);
                e.particle = parts[2];
                e.shape = Config.Shape.valueOf(parts[3]);
                e.motion = Config.Motion.valueOf(parts[4]);
                e.count = Integer.parseInt(parts[5]);
                e.holding = Config.Holding.ANYTHING;
                Config.data.particles.add(e);
            }
            case "emitters" -> Utility.LOGGER.info("autotest: particles={} first={}", Config.data.particles.size(),
                    Config.data.particles.isEmpty() ? "" : Config.data.particles.get(0).particle);
            case "preview" -> Utility.GAME.preview(Config.data.particles.get(Integer.parseInt(parts[1])));
            case "warnings" -> Utility.LOGGER.info("autotest: appleThreshold={} hearts={} potions={}",
                    Config.data.warnings.appleThreshold, Config.data.warnings.hearts, Utility.GAME.healingPotions());
            // preset builtin|save|load name
            case "preset" -> {
                String name = step.substring(step.indexOf(parts[1]) + parts[1].length()).trim();
                try {
                    if (parts[1].equals("save")) Presets.save(name);
                    else if (parts[1].equals("load")) Presets.load(name);
                    else Presets.builtIn(name);
                } catch (java.io.IOException e) {
                    Utility.LOGGER.warn("autotest: preset failed", e);
                }
            }
            case "picture" -> {
                Config.HudImage picture = new Config.HudImage();
                picture.id = "test" + Config.data.images.size();
                picture.file = parts[1];
                Config.data.images.add(picture);
            }
            case "muffle" -> Config.data.sounds.volumes.put(parts[1], Float.parseFloat(parts[2]));
            case "volume" -> Utility.LOGGER.info("autotest: volume factor {}={}", parts[1],
                    Muffler.factor(parts[1], mc.player.getX(), mc.player.getY(), mc.player.getZ(), false));
            case "shulker" -> org.pioneers.utility.mc.Shulkers.forced = Integer.parseInt(parts[1]);
            case "panorama" -> org.pioneers.utility.core.Panorama.take(Utility.GAME);
            case "panostatus" -> Utility.LOGGER.info("autotest: panorama {}", org.pioneers.utility.core.Panorama.status());
            case "drag" -> {
                view.click(Float.parseFloat(parts[1]), Float.parseFloat(parts[2]), 0);
                view.drag(Float.parseFloat(parts[3]), Float.parseFloat(parts[4]), 0, 0);
                view.release(Float.parseFloat(parts[3]), Float.parseFloat(parts[4]));
            }
            case "server" -> {
                Config.Server server = new Config.Server();
                server.name = parts[1];
                server.address = parts[2];
                Config.data.menu.servers.add(server);
            }
            case "paste" -> {
                String before = mc.keyboardHandler.getClipboard();
                mc.keyboardHandler.setClipboard(parts[1]);
                mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(
                        com.mojang.blaze3d.platform.InputConstants.KEY_V, com.mojang.blaze3d.platform.InputConstants.KEYCODE_V,
                        com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL, false));
                mc.keyboardHandler.setClipboard(before);
            }
            case "quit" -> mc.stop();
            default -> Utility.LOGGER.error("autotest: unknown step {}", step);
        }
    }

    /** set page.field value */
    private static Config.ItemGroup group(String name) {
        Config.ItemGroup g = org.pioneers.utility.core.ItemGroups.find(name);
        return g != null ? g : org.pioneers.utility.core.ItemGroups.create(name);
    }

    /** puts the mouse at a point of the screen without moving the real one */
    private static void hover(Minecraft mc, int x, int y) throws ReflectiveOperationException {
        double scale = mc.getWindow().getGuiScale();
        for (String[] axis : new String[][] {{"xpos", Double.toString(x * scale)}, {"ypos", Double.toString(y * scale)}}) {
            java.lang.reflect.Field field = net.minecraft.client.MouseHandler.class.getDeclaredField(axis[0]);
            field.setAccessible(true);
            field.setDouble(mc.mouseHandler, Double.parseDouble(axis[1]));
        }
    }

    /** a second player standing in front of us in enchanted things, for the synced glint */
    private static void friend(Minecraft mc) {
        var profile = new com.mojang.authlib.GameProfile(
                java.util.UUID.fromString("11111111-2222-3333-4444-555555555555"), "Friend");
        var friend = new net.minecraft.client.player.RemotePlayer(mc.level, profile);
        friend.setId(987654);
        float yaw = mc.player.getYRot();
        var ahead = net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw).scale(2.5);
        var side = net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw + 90).scale(1.2);
        friend.setPos(mc.player.position().add(ahead).add(side));
        friend.setYRot(yaw + 180);
        friend.yHeadRot = friend.yBodyRot = yaw + 180;
        var slots = java.util.Map.of(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.item.Items.DIAMOND_SWORD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.item.Items.IRON_CHESTPLATE,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.item.Items.IRON_LEGGINGS);
        slots.forEach((slot, item) -> {
            var stack = new net.minecraft.world.item.ItemStack(item);
            stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            friend.setItemSlot(slot, stack);
        });
        mc.level.addEntity(friend);
    }

    private static void set(String path, String value) throws ReflectiveOperationException {
        String[] names = path.split("\\.");
        Object section = Config.data;
        for (int i = 0; i < names.length - 1; i++) section = section.getClass().getField(names[i]).get(section);
        Field field = section.getClass().getField(names[names.length - 1]);
        Class<?> type = field.getType();
        if (type == boolean.class) field.setBoolean(section, Boolean.parseBoolean(value));
        else if (type == int.class) field.setInt(section, (int) Long.decode(value).longValue());
        else if (type == float.class) field.setFloat(section, Float.parseFloat(value));
        else if (type == String.class) field.set(section, value);
        else {
            for (Object constant : List.of(type.getEnumConstants())) {
                if (constant.toString().equals(value)) field.set(section, constant);
            }
        }
    }

    private static void create(Minecraft mc) {
        String name = "pu_test_" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE,
                new LevelSettings.DifficultySettings(Difficulty.EASY, false, false), true,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, WorldOptions.defaultWithRandomSeed(),
                registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .value().createWorldDimensions(),
                new TitleScreen());
    }
}
