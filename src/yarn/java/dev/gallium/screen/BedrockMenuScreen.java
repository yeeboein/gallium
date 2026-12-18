package dev.gallium.screen;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** The first menu: what do you want to join? (Minecraft 1.21.x version) */
public class BedrockMenuScreen extends Screen {
    private final Screen parent;

    public BedrockMenuScreen(Screen parent) {
        super(Text.literal("Gallium Bedrock"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Bedrock server"),
                b -> client.setScreen(new BedrockConnectScreen(this))).dimensions(cx - 100, 60, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Bedrock Realm"),
                b -> client.setScreen(new RealmsScreen(this))).dimensions(cx - 100, 86, 200, 20).build());
        // Not possible yet, so it is greyed out (see the README).
        ButtonWidget friends = ButtonWidget.builder(Text.literal("Friends' games (not supported yet)"),
                b -> { }).dimensions(cx - 100, 112, 200, 20).build();
        friends.active = false;
        addDrawableChild(friends);
        addDrawableChild(ButtonWidget.builder(Text.literal("Back"), b -> close())
                .dimensions(cx - 100, 148, 200, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 28, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Join a Bedrock server or Realm"), width / 2, 42, 0xA0A0A0);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
