package dev.gallium;

import dev.gallium.bridge.BridgeManager;
import dev.gallium.screen.BedrockConnectScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Entry point (Minecraft 1.21.x). Adds the "Gallium: Bedrock" button and stops the translator on exit. */
public class GalliumClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Put a button on the Multiplayer screen. No mixins: Fabric API lets us add widgets.
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof MultiplayerScreen) {
                Screens.getButtons(screen).add(
                        ButtonWidget.builder(Text.literal("Gallium: Bedrock"),
                                        b -> client.setScreen(new BedrockConnectScreen(screen)))
                                .dimensions(5, 5, 110, 20)
                                .build());
            }
        });

        // Stop the translator when the game closes.
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BridgeManager.stop());
        Runtime.getRuntime().addShutdownHook(new Thread(BridgeManager::stop, "gallium-shutdown"));
    }
}
