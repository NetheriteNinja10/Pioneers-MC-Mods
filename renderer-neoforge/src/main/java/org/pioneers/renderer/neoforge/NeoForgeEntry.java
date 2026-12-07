package org.pioneers.renderer.neoforge;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.color.AutoColor;

/** NeoForge entry point: wires the loader's events to {@link PioneersRenderer}. */
@Mod(value = PioneersRenderer.ID, dist = Dist.CLIENT)
public final class NeoForgeEntry {
    public NeoForgeEntry(IEventBus modBus) {
        AutoColor.fluids = new NeoForgeFluids();
        PioneersRenderer.init(FMLPaths.CONFIGDIR.get());
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(PioneersRenderer.EDITOR);
            event.register(PioneersRenderer.SETTINGS);
            event.register(PioneersRenderer.TOGGLE);
        });
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) (ResourceManager resources) -> PioneersRenderer.reload()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) ->
                PioneersRenderer.tick(net.minecraft.client.Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ClientLevel level) {
                PioneersRenderer.chunkLoaded(level, event.getChunk().getPos().x, event.getChunk().getPos().z);
            }
        });
    }
}
