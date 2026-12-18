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
 * The three endpoints and the headers match the MinecraftAuth library that ViaProxy itself uses
 * (checked by reading its source). I have NOT called the live API, so none of this is tested for real.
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
     * GET /worlds/{id}/join. Returns the address in the form ViaProxy wants.
     * The answer has an "address" and a "networkProtocol" (DEFAULT, NETHERNET or NETHERNET_JSONRPC).
     * Plain Realms are host:port. NetherNet Realms need a special prefix (same as ViaProxy's own Realms tab).
     * A sleeping Realm answers 503 while it wakes up, so we retry a few times.
     */
    public static String join(long id) throws Exception {
        for (int attempt = 0; attempt < 6; attempt++) {
            HttpResponse<String> r = requestRaw("GET", "/worlds/" + id + "/join");
            if (r.statusCode() == 503) { // "not ready yet, try again"
                Thread.sleep(5000);
                continue;
            }
            check(r);
            JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
            String address = o.get("address").getAsString();
            String protocol = str(o, "networkProtocol", "DEFAULT");
            return switch (protocol) {
                case "DEFAULT" -> BridgeManager.backendAddress(address);
                case "NETHERNET" -> "nethernet-xbox://" + address;
                case "NETHERNET_JSONRPC" -> "nethernet-xbox-json-rpc://" + address;
                default -> throw new IllegalStateException("This Realm uses an unknown network type: " + protocol);
            };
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
