package org.pioneers.renderer.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.color.AutoColor;

/** Forge 1.20.1 entry point: wires the loader's events to {@link PioneersRenderer}. Client only. */
@Mod(PioneersRenderer.ID)
public final class ForgeEntry {
    public ForgeEntry() {
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        PioneersRenderer.legacyScreens = true;
        AutoColor.fluids = new ForgeFluids();
        PioneersRenderer.init(FMLPaths.CONFIGDIR.get());
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(PioneersRenderer.EDITOR);
            event.register(PioneersRenderer.SETTINGS);
            event.register(PioneersRenderer.TOGGLE);
        });
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) (ResourceManager resources) -> PioneersRenderer.reload()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) PioneersRenderer.tick(Minecraft.getInstance());
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ClientLevel level) {
                PioneersRenderer.chunkLoaded(level, event.getChunk().getPos().x, event.getChunk().getPos().z);
            }
        });
    }
}
