package org.pioneers.beta.account;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.client.util.Session;
import org.pioneers.beta.Beta;

/**
 * The account the game was started with. A launcher that signed the player in (the Minecraft Launcher, or another
 * that passes a real session) gives "token:ACCESS:UUID"; an offline launch gives "token:0:UUID" or nothing.
 */
public record Account(String name, String token, String uuid) {
    public static Account current() {
        Session session = Beta.minecraft() == null ? null : Beta.minecraft().session;
        if (session == null) return new Account("Player", "", "");
        return of(session.username, session.sessionId);
    }

    static Account of(String name, String sessionId) {
        String token = "";
        String uuid = "";
        if (sessionId != null && sessionId.startsWith("token:")) {
            String[] parts = sessionId.split(":", 3);
            // a token the launcher made up is short; Mojang's are long signed strings
            if (parts.length == 3 && parts[1].length() > 20) {
                token = parts[1];
                uuid = parts[2].replace("-", "").toLowerCase(java.util.Locale.ROOT);
            }
        }
        return new Account(name, token, uuid);
    }

    /** signed in with a Minecraft account, not just a name */
    public boolean real() {
        return !token.isEmpty() && uuid.length() == 32;
    }

    /** the account's id, or the one the game gives this name offline */
    public String id() {
        if (uuid.length() == 32) return uuid;
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
    }

    /** never the token: this can end up in a log */
    @Override
    public String toString() {
        return name + (real() ? " (signed in)" : " (offline)");
    }
}
