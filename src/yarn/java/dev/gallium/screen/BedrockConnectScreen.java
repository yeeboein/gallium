package dev.gallium.screen;

import dev.gallium.Gallium;
import dev.gallium.bridge.BridgeManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Type a Bedrock server address, press Connect. */
public class BedrockConnectScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget addressField;
    private TextFieldWidget versionField;
    private ButtonWidget connectButton;
    private boolean useAccount = false;
    private volatile String status = "Enter a Bedrock server address (default port 19132).";
    private volatile boolean busy = false;
    // Remember what was typed when the screen is rebuilt (window resize).
    private String savedAddress = "";
    private String savedVersion = BridgeManager.DEFAULT_BEDROCK_VERSION;

    public BedrockConnectScreen(Screen parent) {
        super(Text.literal("Gallium: Bedrock"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        addressField = new TextFieldWidget(textRenderer, cx - 100, 60, 200, 20, Text.literal("Address"));
        addressField.setMaxLength(255);
        addressField.setPlaceholder(Text.literal("play.example.com:19132  or  nethernet-lan://192.168.1.20"));
        addressField.setText(savedAddress);
        addDrawableChild(addressField);

        versionField = new TextFieldWidget(textRenderer, cx - 100, 100, 200, 20, Text.literal("Bedrock version"));
        versionField.setMaxLength(32);
        versionField.setText(savedVersion);
        addDrawableChild(versionField);

        addDrawableChild(ButtonWidget.builder(accountLabel(), b -> {
            useAccount = !useAccount;
            b.setMessage(accountLabel());
        }).dimensions(cx - 100, 128, 200, 20).build());

        connectButton = addDrawableChild(ButtonWidget.builder(Text.literal("Connect"), b -> connect())
                .dimensions(cx - 100, 160, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Realms..."),
                        b -> client.setScreen(new RealmsScreen(this)))
                .dimensions(cx + 2, 160, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Back"), b -> close())
                .dimensions(cx - 100, 184, 200, 20).build());
        setInitialFocus(addressField);
    }

    private Text accountLabel() {
        return Text.literal("Use Xbox account in translator: " + (useAccount ? "ON" : "OFF"));
    }

    private void connect() {
        if (busy) return;
        final String addr = addressField.getText();
        final String ver = versionField.getText();
        savedAddress = addr;
        savedVersion = ver;
        if (addr.isBlank()) {
            status = "Please type a server address first.";
            return;
        }
        final String target;
        try {
            target = BridgeManager.backendAddress(addr);
        } catch (IllegalArgumentException e) {
            status = e.getMessage();
            return;
        }
        busy = true;
        connectButton.active = false;
        final boolean account = useAccount;
        Thread t = new Thread(() -> {
            try {
                BridgeManager.startAndConnect(target, ver, account,
                        s -> status = s, a -> Join.join(this, a));
            } catch (Exception e) {
                Gallium.LOGGER.error("Connect failed", e);
                status = "Failed: " + e.getMessage();
            } finally {
                busy = false;
                if (client != null) client.execute(() -> connectButton.active = true);
            }
        }, "gallium-connect");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        ctx.drawCenteredTextWithShadow(textRenderer, title, cx, 20, 0xFFFFFF);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Server address"), cx - 100, 48, 0xA0A0A0);
        ctx.drawTextWithShadow(textRenderer, Text.literal("Bedrock version (as ViaProxy names it)"), cx - 100, 88, 0xA0A0A0);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(status), cx, 216, 0xFFD97757);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
