package dev.gallium.realms;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.gallium.auth.MicrosoftAuth;
import dev.gallium.bridge.BridgeManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Talks to the Bedrock Realms web API.
 * These endpoints are written from memory of how other Bedrock tools do it.
 * I could not reach the live API from my build machine, so NONE of this is tested.
 */
public final class BedrockRealms {
    private static final String BASE = "https://pocket.realms.minecraft.net";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private BedrockRealms() {}

    public record Realm(long id, String name, String owner, String state, boolean expired) {}

    /** GET /worlds */
    public static List<Realm> list() throws Exception {
        JsonObject o = JsonParser.parseString(request("GET", "/worlds").body()).getAsJsonObject();
        List<Realm> out = new ArrayList<>();
        if (o.has("servers")) {
            for (JsonElement e : o.getAsJsonArray("servers")) {
                JsonObject s = e.getAsJsonObject();
                out.add(new Realm(
                        s.get("id").getAsLong(),
                        str(s, "name", "(unnamed)"),
                        str(s, "owner", "?"),
                        str(s, "state", "?"),
                        s.has("expired") && s.get("expired").getAsBoolean()));
            }
        }
        return out;
    }

    /**
     * GET /worlds/{id}/join. Returns {host, port}.
     * A sleeping Realm answers 503 while it wakes up, so we retry a few times.
     */
    public static Object[] join(long id) throws Exception {
        for (int attempt = 0; attempt < 6; attempt++) {
            HttpResponse<String> r = requestRaw("GET", "/worlds/" + id + "/join");
            if (r.statusCode() == 503) { // "not ready yet, try again"
                Thread.sleep(5000);
                continue;
            }
            check(r);
            JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
            return BridgeManager.splitAddress(o.get("address").getAsString());
        }
        throw new IllegalStateException("The Realm is still starting. Try again in a minute.");
    }

    /** Accepts "https://realms.gg/AbCdEf" or just "AbCdEf". POST /invites/v1/link/accept/{code} */
    public static void acceptInvite(String text) throws Exception {
        String code = extractInviteCode(text);
        check(requestRaw("POST", "/invites/v1/link/accept/" + code));
    }

    /** Takes the last piece of the link (after the final slash, without ?query). */
    public static String extractInviteCode(String text) {
        String t = text == null ? "" : text.trim();
        int q = t.indexOf('?');
        if (q >= 0) t = t.substring(0, q);
        while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
        t = t.substring(t.lastIndexOf('/') + 1);
        Matcher m = Pattern.compile("[A-Za-z0-9_-]+").matcher(t);
        if (!m.matches()) throw new IllegalArgumentException("That does not look like a Realms invite.");
        return t;
    }

    // ---------- helpers ----------

    private static HttpResponse<String> request(String method, String path) throws Exception {
        HttpResponse<String> r = requestRaw(method, path);
        check(r);
        return r;
    }

    private static HttpResponse<String> requestRaw(String method, String path) throws Exception {
        MicrosoftAuth.RealmsAuth auth = MicrosoftAuth.getRealmsAuth();
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Authorization", auth.header())
                .header("Client-Version", BridgeManager.DEFAULT_BEDROCK_VERSION)
                .header("User-Agent", "MCPE/UWP")
                .header("Cache-Control", "no-cache")
                .method(method, HttpRequest.BodyPublishers.noBody());
        return HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void check(HttpResponse<String> r) {
        if (r.statusCode() / 100 != 2) {
            throw new IllegalStateException("Realms said HTTP " + r.statusCode()
                    + (r.body().isBlank() ? "" : ": " + r.body().substring(0, Math.min(120, r.body().length()))));
        }
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : fallback;
    }
}
