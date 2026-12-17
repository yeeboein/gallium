package dev.gallium.auth;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.gallium.GalliumClient;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Microsoft sign-in for Realms, using the "device code" flow:
 *   1. We ask for a short code.
 *   2. You type it on a Microsoft web page.
 *   3. We poll until Microsoft says "done" and hands us a refresh token.
 *
 * Then, every time we need to talk to Realms:
 *   refresh token -> Microsoft token -> Xbox user token -> XSTS token for Realms.
 *
 * WARNING: the refresh token is saved UNENCRYPTED in .minecraft/gallium/auth.json.
 * Anyone who can read that file can act as you on Realms. Do not share it.
 */
public final class MicrosoftAuth {
    /**
     * The public Nintendo Switch app id that other Bedrock tools also use.
     * Microsoft could block or change this at any time.
     */
    private static final String CLIENT_ID = "00000000441cc96b";
    private static final String SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";

    private static final String DEVICE_CODE_URL = "https://login.live.com/oauth20_connect.srf";
    private static final String TOKEN_URL = "https://login.live.com/oauth20_token.srf";
    private static final String XBL_USER_URL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    public static final String REALMS_RELYING_PARTY = "https://pocket.realms.minecraft.net/";

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private MicrosoftAuth() {}

    /** What the screen shows the player. */
    public record DeviceCode(String userCode, String verificationUri, String deviceCode,
                             int intervalSeconds, int expiresInSeconds) {}

    /** What Realms wants in its Authorization header. */
    public record RealmsAuth(String uhs, String token) {
        public String header() {
            return "XBL3.0 x=" + uhs + ";" + token;
        }
    }

    // ---------- saved refresh token ----------

    private static Path authFile() {
        return GalliumClient.dataDir().resolve("auth.json");
    }

    public static boolean isSignedIn() {
        return loadRefreshToken() != null;
    }

    public static void signOut() {
        try {
            Files.deleteIfExists(authFile());
        } catch (Exception e) {
            GalliumClient.LOGGER.warn("Could not delete auth.json", e);
        }
    }

    private static String loadRefreshToken() {
        try {
            Path f = authFile();
            if (!Files.isRegularFile(f)) return null;
            JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            return o.has("refresh_token") ? o.get("refresh_token").getAsString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static void saveRefreshToken(String token) throws Exception {
        Files.createDirectories(authFile().getParent());
        JsonObject o = new JsonObject();
        o.addProperty("refresh_token", token); // the ONLY thing we store
        Path f = authFile();
        Files.writeString(f, o.toString());
        try { // best effort: only the owner may read it (ignored on Windows)
            Files.setPosixFilePermissions(f, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        } catch (Exception ignored) {
        }
    }

    // ---------- step 1+2: device code ----------

    public static DeviceCode startDeviceFlow() throws Exception {
        JsonObject o = postForm(DEVICE_CODE_URL, Map.of(
                "client_id", CLIENT_ID,
                "scope", SCOPE,
                "response_type", "device_code"));
        return new DeviceCode(
                o.get("user_code").getAsString(),
                o.get("verification_uri").getAsString(),
                o.get("device_code").getAsString(),
                o.has("interval") ? o.get("interval").getAsInt() : 5,
                o.has("expires_in") ? o.get("expires_in").getAsInt() : 900);
    }

    /** Waits until the player finishes in the browser. Saves the refresh token. Returns false if cancelled. */
    public static boolean pollUntilDone(DeviceCode dc, AtomicBoolean cancelled) throws Exception {
        long deadline = System.currentTimeMillis() + dc.expiresInSeconds() * 1000L;
        long wait = Math.max(dc.intervalSeconds(), 1) * 1000L;
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(wait);
            if (cancelled.get()) return false;
            JsonObject o = postForm(TOKEN_URL, Map.of(
                    "client_id", CLIENT_ID,
                    "grant_type", "urn:ietf:params:oauth:grant-type:device_code",
                    "device_code", dc.deviceCode()));
            if (o.has("access_token")) {
                saveRefreshToken(o.get("refresh_token").getAsString());
                return true;
            }
            String err = o.has("error") ? o.get("error").getAsString() : "unknown";
            if (err.equals("authorization_pending")) continue;
            if (err.equals("slow_down")) { wait += 5000; continue; }
            throw new IllegalStateException("Microsoft sign-in failed: " + err);
        }
        throw new IllegalStateException("The code expired. Press Sign in again.");
    }

    // ---------- the chain, used for each Realms call ----------

    public static RealmsAuth getRealmsAuth() throws Exception {
        String refresh = loadRefreshToken();
        if (refresh == null) throw new IllegalStateException("Not signed in.");

        // Microsoft: refresh token -> access token (and a NEW refresh token; keep it)
        JsonObject ms = postForm(TOKEN_URL, Map.of(
                "client_id", CLIENT_ID,
                "grant_type", "refresh_token",
                "refresh_token", refresh,
                "scope", SCOPE));
        if (!ms.has("access_token")) {
            throw new IllegalStateException("Sign-in expired. Please sign in again.");
        }
        if (ms.has("refresh_token")) saveRefreshToken(ms.get("refresh_token").getAsString());
        String msToken = ms.get("access_token").getAsString();

        // Xbox Live user token
        JsonObject userReq = new JsonObject();
        JsonObject userProps = new JsonObject();
        userProps.addProperty("AuthMethod", "RPS");
        userProps.addProperty("SiteName", "user.auth.xboxlive.com");
        userProps.addProperty("RpsTicket", "t=" + msToken);
        userReq.add("Properties", userProps);
        userReq.addProperty("RelyingParty", "http://auth.xboxlive.com");
        userReq.addProperty("TokenType", "JWT");
        String userToken = postJson(XBL_USER_URL, userReq).get("Token").getAsString();

        // XSTS token for the Realms relying party
        JsonObject xstsReq = new JsonObject();
        JsonObject xstsProps = new JsonObject();
        xstsProps.addProperty("SandboxId", "RETAIL");
        JsonArray tokens = new JsonArray();
        tokens.add(userToken);
        xstsProps.add("UserTokens", tokens);
        xstsReq.add("Properties", xstsProps);
        xstsReq.addProperty("RelyingParty", REALMS_RELYING_PARTY);
        xstsReq.addProperty("TokenType", "JWT");
        JsonObject xsts = postJson(XSTS_URL, xstsReq);

        String uhs = xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui")
                .get(0).getAsJsonObject().get("uhs").getAsString();
        return new RealmsAuth(uhs, xsts.get("Token").getAsString());
    }

    // ---------- tiny HTTP helpers ----------

    private static JsonObject postForm(String url, Map<String, String> form) throws Exception {
        String body = form.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        // The token endpoint answers 400 with {"error":"authorization_pending"} while waiting,
        // so we parse the body whatever the status is.
        return JsonParser.parseString(HTTP.send(req, HttpResponse.BodyHandlers.ofString()).body()).getAsJsonObject();
    }

    private static JsonObject postJson(String url, JsonObject body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("x-xbl-contract-version", "1")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) {
            String hint = "";
            if (r.body().contains("2148916233")) hint = " (This Microsoft account has no Xbox profile.)";
            else if (r.body().contains("2148916238")) hint = " (Child account: add it to a family first.)";
            throw new IllegalStateException("Xbox Live said HTTP " + r.statusCode() + hint);
        }
        return JsonParser.parseString(r.body()).getAsJsonObject();
    }
}
