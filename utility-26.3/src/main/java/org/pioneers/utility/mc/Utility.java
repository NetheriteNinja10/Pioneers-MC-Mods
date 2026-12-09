package org.pioneers.utility.mc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackRepository;
import org.pioneers.utility.core.Config;
import org.pioneers.utility.core.Fx;
import org.pioneers.utility.core.Hud;
import org.pioneers.utility.core.InputTimeline;
import org.pioneers.utility.core.MenuView;
import org.pioneers.utility.core.RawInput;
import org.pioneers.utility.core.ReplacePack;
import org.pioneers.utility.core.Sync;
import org.pioneers.utility.mc.dev.AutoTest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Utility implements ClientModInitializer {
    public static final String ID = "pioneers_utility";
    public static final Logger LOGGER = LoggerFactory.getLogger(ID);
    public static final McGame GAME = new McGame();

    @Override
    public void onInitializeClient() {
        Config.load(FabricLoader.getInstance().getConfigDir().resolve(ID));
        Hud.init(GAME);
        OptOut.register();
        AutoTest.init();

        ClientTickEvents.START_CLIENT_TICK.register(mc -> InputTimeline.tick());
        ClientTickEvents.END_CLIENT_TICK.register(Utility::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "hud"), (graphics, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.gui.hud.isHidden()) return;
            McCanvas canvas = new McCanvas(graphics);
            if (!(mc.gui.screen() instanceof ViewScreen)) Hud.render(canvas, mc.gui.screen() != null);
            Fx.impactOverlay(canvas);
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldFx::render);
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (screen instanceof TitleScreen || screen instanceof PauseScreen pause && pause.showsPauseMenu()) {
                Screens.getWidgets(screen).add(Button.builder(Component.literal("Pioneers Utility"),
                        b -> mc.gui.setScreen(new ViewScreen(new MenuView(GAME), screen)))
                        .bounds(6, 6, 100, 20).build());
            }
            if (screen instanceof TitleScreen) MainMenu.setup(screen);
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
            try {
                java.nio.file.Files.createDirectories(Config.dir.resolve("banners"));
            } catch (IOException e) {
                LOGGER.warn("cannot create banner folder", e);
            }
            Banners.reload();
            rebuildReplacements();
        });
    }

    private static void tick(Minecraft mc) {
        AutoTest.tick(mc);
        if (mc.level == null || mc.player == null) {
            Tracker.reset();
            return;
        }
        Hud.tick();
        Sync.tick(GAME);
        org.pioneers.utility.core.Panorama.tick(GAME);
        Tracker.tick(mc);
        Optimizers.tick(mc);
        if (Config.data.fixes.rawInput) {
            // regain raw input after the window lost focus
            if (!RawInput.active() && mc.mouseHandler.isMouseGrabbed() && mc.isWindowActive()) RawInput.grab();
            else if (RawInput.active() && !mc.isWindowActive()) RawInput.release();
        } else if (RawInput.active()) {
            RawInput.release();
        }
    }

    public static void rebuildReplacements() {
        Minecraft mc = Minecraft.getInstance();
        List<String> vanilla = new ArrayList<>();
        for (String root : new String[] {"textures", "sounds"}) {
            for (Identifier id : mc.getResourceManager().listResources(root, p -> true).keySet()) {
                if (id.getNamespace().equals("minecraft")) vanilla.add(id.getPath());
            }
        }
        try {
            ReplacePack.Result result = ReplacePack.build(Config.dir.resolve("replace"),
                    mc.getResourcePackDirectory(), net.minecraft.SharedConstants.RESOURCE_PACK_FORMAT_MAJOR, vanilla);
            if (!result.unmatched().isEmpty()) LOGGER.warn("replacements with no matching asset: {}", result.unmatched());
            PackRepository repository = mc.getResourcePackRepository();
            repository.reload();
            String id = "file/" + ReplacePack.NAME;
            if (repository.isAvailable(id) && !repository.getSelectedIds().contains(id)) {
                repository.addPack(id);
                mc.options.updateResourcePacks(repository);
                LOGGER.info("replacement pack enabled with {} files", result.files());
            } else if (result.changed()) {
                mc.reloadResourcePacks();
                LOGGER.info("replacement pack rebuilt with {} files", result.files());
            }
        } catch (IOException e) {
            LOGGER.error("cannot build the replacement pack", e);
        }
    }
}
