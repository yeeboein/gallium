package dev.gallium.screen;

import dev.gallium.Gallium;
import dev.gallium.bridge.BridgeManager;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Type a Bedrock server address, press Connect. (Minecraft 26.x version) */
public class BedrockConnectScreen extends Screen {
    private final Screen parent;
    private EditBox addressField;
    private EditBox versionField;
    private Button connectButton;
    private Label statusLabel;
    private boolean useAccount = false;
    private String status = "Enter a Bedrock server address (default port 19132).";
    private volatile boolean busy = false;
    // Remember what was typed when the screen is rebuilt (window resize).
    private String savedAddress = "";
    private String savedVersion = BridgeManager.DEFAULT_BEDROCK_VERSION;

    public BedrockConnectScreen(Screen parent) {
        super(Component.literal("Gallium: Bedrock"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        // Labels are widgets (not drawn by hand) so this works on every 26.x version:
        // the method that draws a screen changed its arguments between 26.3 and 26.4.
        addRenderableWidget(new Label(font, cx, 20, "Gallium: Bedrock", 0xFFFFFF, true));
        addRenderableWidget(new Label(font, cx - 100, 48, "Server address", 0xA0A0A0, false));
        addRenderableWidget(new Label(font, cx - 100, 88, "Bedrock version (as ViaProxy names it)", 0xA0A0A0, false));
        statusLabel = addRenderableWidget(new Label(font, cx, 216, status, 0xD97757, true));
        addressField = new EditBox(font, cx - 100, 60, 200, 20, Component.literal("Address"));
        addressField.setMaxLength(255);
        addressField.setHint(Component.literal("play.example.com:19132  or  nethernet-lan://192.168.1.20"));
        addressField.setValue(savedAddress);
        addRenderableWidget(addressField);

        versionField = new EditBox(font, cx - 100, 100, 200, 20, Component.literal("Bedrock version"));
        versionField.setMaxLength(32);
        versionField.setValue(savedVersion);
        addRenderableWidget(versionField);

        addRenderableWidget(Button.builder(accountLabel(), b -> {
            useAccount = !useAccount;
            b.setMessage(accountLabel());
        }).bounds(cx - 100, 128, 200, 20).build());

        connectButton = addRenderableWidget(Button.builder(Component.literal("Connect"), b -> connect())
                .bounds(cx - 100, 160, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Realms..."),
                        b -> minecraft.setScreenAndShow(new RealmsScreen(this)))
                .bounds(cx + 2, 160, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
                .bounds(cx - 100, 184, 200, 20).build());
        setInitialFocus(addressField);
    }

    private Component accountLabel() {
        return Component.literal("Use Xbox account in translator: " + (useAccount ? "ON" : "OFF"));
    }

    private void connect() {
        if (busy) return;
        final String addr = addressField.getValue();
        final String ver = versionField.getValue();
        savedAddress = addr;
        savedVersion = ver;
        if (addr.isBlank()) {
            setStatus("Please type a server address first.");
            return;
        }
        final String target;
        try {
            target = BridgeManager.backendAddress(addr);
        } catch (IllegalArgumentException e) {
            setStatus(e.getMessage());
            return;
        }
        busy = true;
        connectButton.active = false;
        final boolean account = useAccount;
        Thread t = new Thread(() -> {
            try {
                BridgeManager.startAndConnect(target, ver, account,
                        this::setStatus, a -> Join.join(this, a));
            } catch (Exception e) {
                Gallium.LOGGER.error("Connect failed", e);
                setStatus("Failed: " + e.getMessage());
            } finally {
                busy = false;
                if (minecraft != null) minecraft.execute(() -> connectButton.active = true);
            }
        }, "gallium-connect");
        t.setDaemon(true);
        t.start();
    }

    /** Safe to call from any thread. */
    private void setStatus(String text) {
        status = text;
        if (minecraft != null) minecraft.execute(() -> {
            if (statusLabel != null) statusLabel.set(status);
        });
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }
}
