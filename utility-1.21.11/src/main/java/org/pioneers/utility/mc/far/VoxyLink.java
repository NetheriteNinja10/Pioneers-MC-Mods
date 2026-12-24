package org.pioneers.utility.mc.far;

import java.nio.file.Path;
import me.cortex.voxy.client.VoxyClientInstance;
import me.cortex.voxy.client.config.VoxyConfig;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.service.VoxelIngestService;
import me.cortex.voxy.commonImpl.VoxyCommon;
import me.cortex.voxy.commonImpl.WorldIdentifier;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * The only class that may name Voxy's, so nothing happens without it. Render thread only: Voxy starts and stops there,
 * so it can not go away in the middle of a call.
 */
final class VoxyLink {
    /** Sections Voxy still has to work through before it gets more. */
    private static final int BUSY = 3000;

    private VoxyLink() {
    }

    /** How far Voxy draws, in chunks. 0 if it is off or does not take in terrain. */
    static int reach() {
        // Not a word to its config before it runs: Voxy switches itself off if that is loaded too early
        if (!(VoxyCommon.getInstance() instanceof VoxyClientInstance v) || !v.isRunning()) return 0;
        VoxyConfig c = VoxyConfig.CONFIG;
        if (!c.isRenderingEnabled() || !c.ingestEnabled) return 0;
        return (int) Math.ceil(c.sectionRenderDistance * 32);
    }

    /** Next to Voxy's own files for this world, so that whoever deletes those deletes this as well. Null if Voxy is off. */
    static Path folder(ClientLevel level) {
        WorldIdentifier id = WorldIdentifier.of(level);
        if (id == null || !(VoxyCommon.getInstance() instanceof VoxyClientInstance v)) return null;
        return v.getStorageBasePath().resolve(id.getWorldId()).resolve("pioneers_far");
    }

    static boolean busy() {
        var v = VoxyCommon.getInstance();
        return v == null || !v.isRunning() || v.getIngestService().getTaskCount() > BUSY;
    }

    /** Changes when Voxy is started anew. Null if it is off. */
    static Object instance() {
        return VoxyCommon.getInstance();
    }

    /** Everything it got is worked through. What is not when Voxy stops, it throws away. */
    static boolean idle() {
        var v = VoxyCommon.getInstance();
        return v != null && v.isRunning() && v.getIngestService().getTaskCount() == 0;
    }

    /** False if Voxy did not take it. */
    static boolean give(ClientLevel level, FarChunk chunk) {
        WorldEngine engine = WorldIdentifier.ofEngine(level);
        if (engine == null || !engine.isLive()) return false;
        for (int i = 0; i < chunk.sections().length; i++) {
            if (!VoxelIngestService.rawIngest(engine, chunk.sections()[i], chunk.x(), level.getMinSectionY() + i, chunk.z(),
                    chunk.block()[i], chunk.sky()[i])) return false;
        }
        return true;
    }
}
