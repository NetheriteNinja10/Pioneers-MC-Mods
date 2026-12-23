package org.pioneers.beta.account;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/** The few things asked of Mojang: who a name is, what they wear, and joining a server. */
public final class Mojang {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final String NAMES = "https://api.mojang.com/users/profiles/minecraft/";
    private static final String PROFILES = "https://sessionserver.mojang.com/session/minecraft/profile/";
    private static final String JOIN = "https://sessionserver.mojang.com/session/minecraft/join";
    private static final String TEXTURES = "textures.minecraft.net";

    /** where a player's skin and cape are; either may be null */
    public record Textures(String skin, boolean slim, String cape) {
        public static final Textures NONE = new Textures(null, false, null);
    }

    private Mojang() {
    }

    /** the id of the account with this name, or null when there is none */
    public static String uuidOf(String name) throws IOException {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) return null;
        HttpResponse<String> r = get(NAMES + name);
        if (r.statusCode() == 404 || r.statusCode() == 204) return null;
        if (r.statusCode() != 200) throw new IOException("name lookup: HTTP " + r.statusCode());
        JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
        return o.get("id").getAsString();
    }

    public static Textures textures(String uuid) throws IOException {
        if (!uuid.matches("[0-9a-f]{32}")) return Textures.NONE;
        HttpResponse<String> r = get(PROFILES + uuid);
        if (r.statusCode() == 204 || r.statusCode() == 404) return Textures.NONE;
        if (r.statusCode() != 200) throw new IOException("profile: HTTP " + r.statusCode());
        return parseProfile(r.body());
    }

    static Textures parseProfile(String body) throws IOException {
        try {
            for (JsonElement e : JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("properties")) {
                JsonObject property = e.getAsJsonObject();
                if (!property.get("name").getAsString().equals("textures")) continue;
                String json = new String(Base64.getDecoder().decode(property.get("value").getAsString()), StandardCharsets.UTF_8);
                JsonObject textures = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures");
                String skin = null;
                String cape = null;
                boolean slim = false;
                if (textures.has("SKIN")) {
                    JsonObject s = textures.getAsJsonObject("SKIN");
                    skin = textureUrl(s.get("url").getAsString());
                    slim = s.has("metadata") && s.getAsJsonObject("metadata").get("model").getAsString().equals("slim");
                }
                if (textures.has("CAPE")) cape = textureUrl(textures.getAsJsonObject("CAPE").get("url").getAsString());
                return new Textures(skin, slim, cape);
            }
            return Textures.NONE;
        } catch (RuntimeException e) {
            throw new IOException("unreadable profile", e);
        }
    }

    /** only Mojang's texture server, over https */
    static String textureUrl(String url) throws IOException {
        URI uri = URI.create(url);
        if (!TEXTURES.equals(uri.getHost()) || uri.getRawPath() == null) throw new IOException("unexpected texture address");
        return "https://" + TEXTURES + uri.getRawPath();
    }

    public static byte[] download(String url) throws IOException {
        try {
            HttpResponse<byte[]> r = HTTP.send(request(url).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() != 200) throw new IOException("texture: HTTP " + r.statusCode());
            if (r.body().length > 1 << 20) throw new IOException("texture too large");
            return r.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    /**
     * Tells Mojang this account is joining the server with that id, which is how an online-mode server checks who
     * connects. The token goes to Mojang's session server only.
     */
    public static void join(Account account, String serverId) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("accessToken", account.token());
        body.addProperty("selectedProfile", account.uuid());
        body.addProperty("serverId", serverId);
        try {
            HttpRequest request = request(JOIN).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            HttpResponse<String> r = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 204 && r.statusCode() != 200) {
                throw new IOException(r.statusCode() == 403 ? "the sign-in has expired: restart from the launcher"
                        : "Mojang refused the join (HTTP " + r.statusCode() + ")");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }

    private static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("User-Agent", "PioneersBeta");
    }

    private static HttpResponse<String> get(String url) throws IOException {
        try {
            return HTTP.send(request(url).GET().build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
    }
}
