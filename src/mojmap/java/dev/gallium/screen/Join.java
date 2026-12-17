package dev.gallium.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** The one place that tells Minecraft (26.x) to join the local translator. */
final class Join {
    private Join() {}

    static void join(Screen parent, String localAddress) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> ConnectScreen.startConnecting(
                parent, mc, ServerAddress.parseString(localAddress),
                new ServerData("Gallium (Bedrock)", localAddress, ServerData.Type.OTHER),
                false, null));
    }
}
