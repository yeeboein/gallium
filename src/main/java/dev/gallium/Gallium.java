package dev.gallium;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/** Shared bits. Has no Minecraft code, so it is the same for every Minecraft version. */
public final class Gallium {
    public static final String MOD_ID = "gallium";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private Gallium() {}

    /** Everything Gallium saves lives in .minecraft/gallium/ */
    public static Path dataDir() {
        return FabricLoader.getInstance().getGameDir().resolve("gallium");
    }
}
