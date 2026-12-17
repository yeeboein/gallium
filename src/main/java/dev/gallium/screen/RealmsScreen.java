package dev.gallium.screen;

import dev.gallium.GalliumClient;
import dev.gallium.auth.MicrosoftAuth;
import dev.gallium.bridge.BridgeManager;
import dev.gallium.realms.BedrockRealms;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Sign in with Microsoft, see your Realms, join one, or accept an invite link. */
public class RealmsScreen extends Screen {
    private final Screen parent;
    private volatile List<BedrockRealms.Realm> realms = List.of();
    private volatile String status = "";
    private volatile boolean busy = false;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private String savedInvite = "";
    private TextFieldWidget inviteField;

    public RealmsScreen(Screen parent) {
        super(Text.literal("Gallium: Bedrock Realms"));
        this.parent = parent;
        status = MicrosoftAuth.isSignedIn() ? "Signed in. Press Refresh." : "Not signed in.";
    }

    @Override
    protected void init() {
        int cx = width / 2;
        boolean signedIn = MicrosoftAuth.isSignedIn();

        if (!signedIn) {
            addDrawableChild(ButtonWidget.builder(Text.literal("Sign in"), b -> signIn())
                    .dimensions(cx - 100, 40, 200, 20).build());
        } else {
            addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> refresh())
                    .dimensions(cx - 100, 40, 98, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Sign out"), b -> {
                MicrosoftAuth.signOut();
                realms = List.of();
                status = "Signed out. auth.json deleted.";
                clearAndInit();
            }).dimensions(cx + 2, 40, 98, 20).build());

            // invite box
            inviteField = new TextFieldWidget(textRenderer, cx - 100, 68, 148, 20, Text.literal("Invite"));
            inviteField.setMaxLength(200);
            inviteField.setPlaceholder(Text.literal("realms.gg link or code"));
            inviteField.setText(savedInvite);
            addDrawableChild(inviteField);
            addDrawableChild(ButtonWidget.builder(Text.literal("Accept invite"), b -> acceptInvite())
                    .dimensions(cx + 52, 68, 48, 20).build());

            // one button per Realm (only as many as fit on screen)
            int y = 98;
            int maxRows = Math.max(0, (height - 98 - 56) / 24);
            int shown = 0;
            for (BedrockRealms.Realm r : realms) {
                if (shown++ >= maxRows) break;
                String label = r.name() + " (" + r.owner() + ")" + (r.expired() ? " - expired" : "");
                ButtonWidget bw = ButtonWidget.builder(Text.literal(label), b -> joinRealm(r))
                        .dimensions(cx - 100, y, 200, 20).build();
                bw.active = !r.expired();
                addDrawableChild(bw);
                y += 24;
            }
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Add account in ViaProxy window"), b -> openViaProxy())
                .dimensions(cx - 100, height - 52, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Back"), b -> close())
                .dimensions(cx - 100, height - 28, 200, 20).build());
    }

    // ---- actions (each runs on its own thread so the game does not freeze) ----

    private void work(String name, ThrowingRunnable job) {
        if (busy) return;
        busy = true;
        Thread t = new Thread(() -> {
            try {
                job.run();
            } catch (Exception e) {
                GalliumClient.LOGGER.error("{} failed", name, e);
                status = "Failed: " + e.getMessage();
            } finally {
                busy = false;
            }
        }, "gallium-" + name);
        t.setDaemon(true);
        t.start();
    }

    private void signIn() {
        cancelled.set(false);
        work("signin", () -> {
            status = "Asking Microsoft for a code...";
            MicrosoftAuth.DeviceCode dc = MicrosoftAuth.startDeviceFlow();
            client.execute(() -> {
                client.keyboard.setClipboard(dc.userCode());   // copy the code for the player
                try {
                    Util.getOperatingSystem().open(URI.create(dc.verificationUri()));
                } catch (Exception ignored) {
                }
            });
            status = "Code " + dc.userCode() + " copied. Paste it at " + dc.verificationUri();
            if (MicrosoftAuth.pollUntilDone(dc, cancelled)) {
                status = "Signed in!";
                client.execute(this::clearAndInit);
                loadRealms();
            }
        });
    }

    private void refresh() {
        work("refresh", this::loadRealms);
    }

    private void loadRealms() throws Exception {
        status = "Loading Realms...";
        realms = BedrockRealms.list();
        status = realms.isEmpty() ? "No Realms found. Accept an invite?" : "Pick a Realm.";
        client.execute(this::clearAndInit);
    }

    private void acceptInvite() {
        savedInvite = inviteField.getText();
        work("invite", () -> {
            status = "Accepting invite...";
            BedrockRealms.acceptInvite(savedInvite);
            savedInvite = "";
            loadRealms();
        });
    }

    private void joinRealm(BedrockRealms.Realm r) {
        work("join", () -> {
            status = "Asking Realms where " + r.name() + " lives...";
            Object[] hp = BedrockRealms.join(r.id());
            // A Realm needs the translator to be signed in to Xbox too.
            BridgeManager.startAndConnect(this, (String) hp[0], (Integer) hp[1],
                    BridgeManager.DEFAULT_BEDROCK_VERSION, true, s -> status = s);
        });
    }

    private void openViaProxy() {
        work("viaproxy-gui", () -> {
            status = "Opening ViaProxy. Add your Microsoft account in its Accounts tab, then close it.";
            BridgeManager.openViaProxyGui(s -> status = s);
        });
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 14, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(status), width / 2, 26, 0xFFD97757);
    }

    @Override
    public void removed() {
        cancelled.set(true); // stop polling Microsoft if the screen is closed
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
