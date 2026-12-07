package org.pioneers.utility.core;

/** What the current server (or another mod) has switched off. Nothing here is saved to the config. */
public final class ServerPolicy {
    /** the server sent marlowcrystal:opt_out on this connection */
    public static volatile boolean crystalOptOut;
    /** Marlow's own optimizer is installed: it owns the channel and does the job, so ours stays off */
    public static boolean marlowInstalled;

    private ServerPolicy() {
    }

    public static boolean crystalBlocked() {
        return crystalOptOut || marlowInstalled;
    }

    /** why the crystal optimizer is off, or null */
    static String crystalReason() {
        if (crystalOptOut) return "Disabled by this server until you disconnect";
        return marlowInstalled ? "Off: Marlow's Crystal Optimizer is installed" : null;
    }
}
