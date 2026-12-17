package dev.gallium;

import java.net.URI;
import java.util.Locale;

/**
 * Opens a web page in the player's browser.
 * Written with plain operating-system commands so it does not depend on any
 * Minecraft method (those change between Minecraft versions).
 */
public final class Browser {
    private Browser() {}

    public static void open(URI uri) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String url = uri.toString();
        try {
            if (os.contains("win")) {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", url).start();
            } else {
                new ProcessBuilder("xdg-open", url).start();
            }
        } catch (Exception e) {
            // Not fatal: the code is already on the clipboard and the address is shown on screen.
            Gallium.LOGGER.warn("Could not open the browser for {}", url, e);
        }
    }
}
