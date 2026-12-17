package dev.gallium.screen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;

/** The one place that tells Minecraft (1.21.x) to join the local translator. */
final class Join {
    private Join() {}

    static void join(Screen parent, String localAddress) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> ConnectScreen.connect(
                parent, mc, ServerAddress.parse(localAddress),
                new ServerInfo("Gallium (Bedrock)", localAddress, ServerInfo.ServerType.OTHER),
                false, null));
    }
}
