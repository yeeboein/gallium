package dev.gallium.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.gallium.GalliumClient;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.Consumer;

/**
 * Downloads the ViaProxy jar (once) into .minecraft/gallium/.
 * ViaProxy is the translator. We never modify it.
 */
public final class ViaProxyInstaller {
    private static final String LATEST_RELEASE =
            "https://api.github.com/repos/ViaVersion/ViaProxy/releases/latest";

    private ViaProxyInstaller() {}

    public static Path jarPath() {
        return GalliumClient.dataDir().resolve("ViaProxy.jar");
    }

    /** Returns the jar. Downloads it first if we do not have it yet. */
    public static Path ensureInstalled(Consumer<String> status) throws Exception {
        Path jar = jarPath();
        if (Files.isRegularFile(jar) && Files.size(jar) > 0) {
            return jar;
        }
        Files.createDirectories(jar.getParent());

        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).build();

        status.accept("Looking up the latest ViaProxy release...");
        HttpRequest req = HttpRequest.newBuilder(URI.create(LATEST_RELEASE))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "gallium-mod")
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("GitHub answered " + resp.statusCode()
                    + ". Download ViaProxy by hand and save it as " + jar);
        }

        JsonObject release = JsonParser.parseString(resp.body()).getAsJsonObject();
        JsonArray assets = release.getAsJsonArray("assets");
        String url = null, name = null, digest = null;
        // Pick the real jar, not a sources/javadoc jar. (Asset names not verified; see README.)
        for (JsonElement e : assets) {
            JsonObject a = e.getAsJsonObject();
            String n = a.get("name").getAsString();
            if (n.endsWith(".jar") && !n.contains("sources") && !n.contains("javadoc")) {
                url = a.get("browser_download_url").getAsString();
                name = n;
                digest = a.has("digest") && !a.get("digest").isJsonNull() ? a.get("digest").getAsString() : null;
                break;
            }
        }
        if (url == null) {
            throw new IllegalStateException("No .jar found in the latest ViaProxy release.");
        }

        status.accept("Downloading " + name + " ...");
        Path tmp = jar.resolveSibling("ViaProxy.jar.part");
        HttpRequest dl = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "gallium-mod").build();
        HttpResponse<InputStream> dr = http.send(dl, HttpResponse.BodyHandlers.ofInputStream());
        if (dr.statusCode() != 200) {
            throw new IllegalStateException("Download failed: HTTP " + dr.statusCode());
        }
        try (InputStream in = dr.body()) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
        }

        // If GitHub gave us a checksum, check it.
        if (digest != null && digest.startsWith("sha256:")) {
            String want = digest.substring("sha256:".length());
            String got = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(tmp)));
            if (!want.equalsIgnoreCase(got)) {
                Files.deleteIfExists(tmp);
                throw new IllegalStateException("ViaProxy download is corrupt (checksum mismatch).");
            }
        }

        Files.move(tmp, jar, StandardCopyOption.REPLACE_EXISTING);
        GalliumClient.LOGGER.info("Installed {} to {}", name, jar);
        return jar;
    }
}
