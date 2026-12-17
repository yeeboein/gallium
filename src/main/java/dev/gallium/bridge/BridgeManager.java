package dev.gallium.bridge;

import dev.gallium.GalliumClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;

import java.io.File;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Starts ViaProxy as a child process and tells Minecraft to join it.
 *
 * Picture:  Java game  <->  ViaProxy on 127.0.0.1:PORT  <->  Bedrock server
 */
public final class BridgeManager {
    /** ViaProxy's own name for the Bedrock version it supports (checked in ViaBedrock source). */
    public static final String DEFAULT_BEDROCK_VERSION = "1.26.70";
    public static final int BEDROCK_DEFAULT_PORT = 19132;

    private static Process process;

    private BridgeManager() {}

    /** Turns "1.26.70" into "Bedrock 1.26.70". Leaves "Bedrock 1.26.70" alone. */
    public static String versionName(String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) t = DEFAULT_BEDROCK_VERSION;
        return t.regionMatches(true, 0, "Bedrock", 0, 7) ? t : "Bedrock " + t;
    }

    /** "host" or "host:port" -> {host, port}. Port defaults to 19132. */
    public static Object[] splitAddress(String text) {
        String t = text.trim();
        int colon = t.lastIndexOf(':');
        // Only one colon means host:port. More than one is an IPv6 address; keep it whole.
        if (colon > 0 && t.indexOf(':') == colon) {
            try {
                return new Object[]{t.substring(0, colon), Integer.parseInt(t.substring(colon + 1).trim())};
            } catch (NumberFormatException ignored) {
                throw new IllegalArgumentException("The port is not a number.");
            }
        }
        return new Object[]{t, BEDROCK_DEFAULT_PORT};
    }

    /**
     * Runs on a worker thread. Installs ViaProxy if needed, starts it, waits for the port,
     * then joins. Calls status.accept(...) with short messages for the screen.
     */
    public static void startAndConnect(Screen parent, String host, int port, String version,
                                       boolean useAccount, Consumer<String> status) throws Exception {
        stop(); // only one translator at a time

        Path jar = ViaProxyInstaller.ensureInstalled(status);
        int localPort = freePort();
        List<String> cmd = buildCommand(jar, localPort, host, port, version, useAccount);

        status.accept("Starting the translator...");
        Path dir = viaProxyDir();
        Files.createDirectories(dir);
        File log = dir.resolve("gallium-viaproxy.log").toFile();
        ProcessBuilder pb = new ProcessBuilder(cmd)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log);
        GalliumClient.LOGGER.info("Starting ViaProxy: {}", cmd);
        Process p = pb.start();
        synchronized (BridgeManager.class) {
            process = p;
        }

        // Wait for ViaProxy to open its port (first start can be slow).
        long deadline = System.currentTimeMillis() + 90_000;
        while (!portOpen(localPort)) {
            if (!p.isAlive()) {
                stop();
                throw new IllegalStateException("The translator stopped early. See " + log);
            }
            if (System.currentTimeMillis() > deadline) {
                stop();
                throw new IllegalStateException("The translator did not open its port in 90 s. See " + log);
            }
            Thread.sleep(300);
        }

        status.accept("Joining...");
        MinecraftClient mc = MinecraftClient.getInstance();
        String local = "127.0.0.1:" + localPort;
        mc.execute(() -> ConnectScreen.connect(
                parent, mc, ServerAddress.parse(local),
                new ServerInfo("Gallium (Bedrock)", local, ServerInfo.ServerType.OTHER),
                false, null));
    }

    /**
     * Opens ViaProxy's own window (no arguments = GUI). Used once to add a Microsoft account.
     */
    public static void openViaProxyGui(Consumer<String> status) throws Exception {
        Path jar = ViaProxyInstaller.ensureInstalled(status);
        Files.createDirectories(viaProxyDir());
        new ProcessBuilder(javaExe(), "-jar", jar.toString())
                .directory(viaProxyDir().toFile())
                .start();
    }

    /** The exact command line. Flag names were read from ViaProxy's source (see README). */
    static List<String> buildCommand(Path jar, int localPort, String host, int port,
                                     String version, boolean useAccount) {
        List<String> cmd = new ArrayList<>();
        cmd.add(javaExe());
        cmd.add("-jar");
        cmd.add(jar.toString());
        cmd.add("cli");
        cmd.add("--bind-address");
        cmd.add("127.0.0.1:" + localPort);
        cmd.add("--backend-address");   // "--target-address" is a hidden alias of this
        cmd.add(host.contains(":") ? "[" + host + "]:" + port : host + ":" + port);
        cmd.add("--backend-version");   // "--target-version" is a hidden alias of this
        cmd.add(versionName(version));
        cmd.add("--auth-method");
        cmd.add(useAccount ? "account" : "none");
        if (useAccount) {
            // Index in ViaProxy's own account list (0 = first account you added there).
            cmd.add("--minecraft-account-index");
            cmd.add("0");
        }
        return cmd;
    }

    public static synchronized void stop() {
        if (process != null) {
            process.destroy();
            try {
                if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly();
            } catch (InterruptedException e) {
                process.destroyForcibly();
                Thread.currentThread().interrupt();
            }
            process = null;
        }
    }

    private static Path viaProxyDir() {
        return GalliumClient.dataDir().resolve("viaproxy");
    }

    private static String javaExe() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    private static int freePort() throws Exception {
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return s.getLocalPort();
        }
    }

    private static boolean portOpen(int port) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 200);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
