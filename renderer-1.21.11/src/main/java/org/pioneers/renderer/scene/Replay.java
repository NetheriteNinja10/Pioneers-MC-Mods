package org.pioneers.renderer.scene;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.pioneers.renderer.PioneersRenderer;

/**
 * What we ask of Flashback: whether a replay is open, which tick it shows, and whether it is being exported. Asked by
 * name, so Flashback is neither needed to build this mod nor to run it.
 */
public final class Replay {
    private static boolean looked, broken;
    private static Method isInReplay, getReplayServer, partialTick, goTo, metadata, settings, startTick, currentTick;
    private static Field exportJob, identifier;

    private Replay() {
    }

    private static boolean present() {
        if (!looked) {
            looked = true;
            try {
                Class<?> flashback = Class.forName("com.moulberry.flashback.Flashback");
                Class<?> server = Class.forName("com.moulberry.flashback.playback.ReplayServer");
                Class<?> job = Class.forName("com.moulberry.flashback.exporting.ExportJob");
                isInReplay = flashback.getMethod("isInReplay");
                getReplayServer = flashback.getMethod("getReplayServer");
                exportJob = flashback.getField("EXPORT_JOB");
                partialTick = server.getMethod("getPartialReplayTick");
                goTo = server.getMethod("goToReplayTick", int.class);
                metadata = server.getMethod("getMetadata");
                identifier = metadata.getReturnType().getField("replayIdentifier");
                settings = job.getMethod("getSettings");
                startTick = settings.getReturnType().getMethod("startTick");
                currentTick = job.getMethod("getCurrentTickDouble");
            } catch (ClassNotFoundException e) {
                broken = true; // not installed
            } catch (ReflectiveOperationException | RuntimeException e) {
                broken = true;
                PioneersRenderer.LOGGER.warn("This Flashback version is not one the scene editor knows: no timeline", e);
            }
        }
        return !broken;
    }

    public static boolean open() {
        if (!present()) return false;
        try {
            return (boolean) isInReplay.invoke(null) && getReplayServer.invoke(null) != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    public static boolean exporting() {
        if (!present()) return false;
        try {
            return exportJob.get(null) != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** The replay tick on screen: during an export, the one of the frame being made. */
    public static double tick() {
        if (!open()) return 0;
        try {
            Object job = exportJob.get(null);
            if (job != null) return (int) startTick.invoke(settings.invoke(job)) + (double) currentTick.invoke(job);
            return (double) partialTick.invoke(getReplayServer.invoke(null));
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    public static String id() {
        try {
            return String.valueOf(identifier.get(metadata.invoke(getReplayServer.invoke(null))));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "unknown";
        }
    }

    public static void jumpTo(double tick) {
        if (!open()) return;
        try {
            goTo.invoke(getReplayServer.invoke(null), (int) Math.round(tick));
        } catch (ReflectiveOperationException e) {
            PioneersRenderer.LOGGER.warn("Could not jump in the replay", e);
        }
    }
}
