package org.pioneers.renderer.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.pioneers.renderer.PioneersRenderer;
import org.pioneers.renderer.color.AutoColor;

/** Fabric entry point: wires the loader's events to {@link PioneersRenderer}. */
public final class FabricEntry implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(PioneersRenderer.EDITOR);
        KeyBindingHelper.registerKeyBinding(PioneersRenderer.SETTINGS);
        KeyBindingHelper.registerKeyBinding(PioneersRenderer.TOGGLE);
        KeyBindingHelper.registerKeyBinding(PioneersRenderer.SCENE);
        AutoColor.fluids = new FabricFluids();
        PioneersRenderer.init(FabricLoader.getInstance().getConfigDir());
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new Reload());
        ClientTickEvents.END_CLIENT_TICK.register(PioneersRenderer::tick);
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) ->
                PioneersRenderer.chunkLoaded(level, chunk.getPos().x, chunk.getPos().z));
    }

    private static final class Reload implements SimpleSynchronousResourceReloadListener {
        @Override
        public Identifier getFabricId() {
            return Identifier.fromNamespaceAndPath(PioneersRenderer.ID, "colour_light");
        }

        @Override
        public void onResourceManagerReload(ResourceManager resources) {
            PioneersRenderer.reload();
        }
    }
}
