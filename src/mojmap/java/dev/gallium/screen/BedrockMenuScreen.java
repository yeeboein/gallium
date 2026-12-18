package dev.gallium.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The first menu: what do you want to join? (Minecraft 26.x version) */
public class BedrockMenuScreen extends Screen {
    private final Screen parent;

    public BedrockMenuScreen(Screen parent) {
        super(Component.literal("Gallium Bedrock"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        addRenderableWidget(new Label(font, cx, 28, "Gallium Bedrock", 0xFFFFFF, true));
        addRenderableWidget(new Label(font, cx, 42, "Join a Bedrock server or Realm", 0xA0A0A0, true));
        addRenderableWidget(Button.builder(Component.literal("Bedrock server"),
                b -> minecraft.setScreenAndShow(new BedrockConnectScreen(this))).bounds(cx - 100, 60, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Bedrock Realm"),
                b -> minecraft.setScreenAndShow(new RealmsScreen(this))).bounds(cx - 100, 86, 200, 20).build());
        // Not possible yet, so it is greyed out (see the README).
        Button friends = Button.builder(Component.literal("Friends' games (not supported yet)"),
                b -> { }).bounds(cx - 100, 112, 200, 20).build();
        friends.active = false;
        addRenderableWidget(friends);
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
                .bounds(cx - 100, 148, 200, 20).build());
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }
}
