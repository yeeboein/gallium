package dev.gallium.screen;

import dev.gallium.Gallium;
import dev.gallium.auth.MicrosoftAuth;
import dev.gallium.bridge.BridgeManager;
import dev.gallium.realms.BedrockRealms;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import dev.gallium.Browser;

import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Sign in with Microsoft, see your Realms, join one, or accept an invite link. */
public class RealmsScreen extends Screen {
    private final Screen parent;
    private volatile List<BedrockRealms.Realm> realms = List.of();
    private String status = "";
    private Label statusLabel;
    private volatile boolean busy = false;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private String savedInvite = "";
    private EditBox inviteField;

    public RealmsScreen(Screen parent) {
        super(Component.literal("Gallium: Bedrock Realms"));
        this.parent = parent;
        setStatus(MicrosoftAuth.isSignedIn() ? "Signed in. Press Refresh." : "Not signed in.");
    }

    @Override
    protected void init() {
        int cx = width / 2;
        // Labels are widgets so this works on every 26.x version (see BedrockConnectScreen).
        addRenderableWidget(new Label(font, cx, 14, "Gallium: Bedrock Realms", 0xFFFFFF, true));
        statusLabel = addRenderableWidget(new Label(font, cx, 26, status, 0xD97757, true));
        boolean signedIn = MicrosoftAuth.isSignedIn();

        if (!signedIn) {
            addRenderableWidget(Button.builder(Component.literal("Sign in"), b -> signIn())
                    .bounds(cx - 100, 40, 200, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> refresh())
                    .bounds(cx - 100, 40, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Sign out"), b -> {
                MicrosoftAuth.signOut();
                realms = List.of();
                setStatus("Signed out. auth.json deleted.");
                rebuildWidgets();
            }).bounds(cx + 2, 40, 98, 20).build());

            // invite box
            inviteField = new EditBox(font, cx - 100, 68, 148, 20, Component.literal("Invite"));
            inviteField.setMaxLength(200);
            inviteField.setHint(Component.literal("realms.gg link or code"));
            inviteField.setValue(savedInvite);
            addRenderableWidget(inviteField);
            addRenderableWidget(Button.builder(Component.literal("Accept invite"), b -> acceptInvite())
                    .bounds(cx + 52, 68, 48, 20).build());

            // one button per Realm (only as many as fit on screen)
            int y = 98;
            int maxRows = Math.max(0, (height - 98 - 56) / 24);
            int shown = 0;
            for (BedrockRealms.Realm r : realms) {
                if (shown++ >= maxRows) break;
                String label = r.name() + " (" + r.owner() + ")" + (r.expired() ? " - expired" : "");
                Button bw = Button.builder(Component.literal(label), b -> joinRealm(r))
                        .bounds(cx - 100, y, 200, 20).build();
                bw.active = !r.expired();
                addRenderableWidget(bw);
                y += 24;
            }
        }

        addRenderableWidget(Button.builder(Component.literal("Add account in ViaProxy window"), b -> openViaProxy())
                .bounds(cx - 100, height - 52, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
                .bounds(cx - 100, height - 28, 200, 20).build());
    }

    // ---- actions (each runs on its own thread so the game does not freeze) ----

    private void work(String name, ThrowingRunnable job) {
        if (busy) return;
        busy = true;
        Thread t = new Thread(() -> {
            try {
                job.run();
            } catch (Exception e) {
                Gallium.LOGGER.error("{} failed", name, e);
                setStatus("Failed: " + e.getMessage());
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
            setStatus("Asking Microsoft for a code...");
            MicrosoftAuth.DeviceCode dc = MicrosoftAuth.startDeviceFlow();
            minecraft.execute(() -> {
                minecraft.keyboardHandler.setClipboard(dc.userCode());   // copy the code for the player
                try {
                    Browser.open(URI.create(dc.verificationUri()));
                } catch (Exception ignored) {
                }
            });
            setStatus("Code " + dc.userCode() + " copied. Paste it at " + dc.verificationUri());
            if (MicrosoftAuth.pollUntilDone(dc, cancelled)) {
                setStatus("Signed in!");
                minecraft.execute(this::rebuildWidgets);
                loadRealms();
            }
        });
    }

    private void refresh() {
        work("refresh", this::loadRealms);
    }

    private void loadRealms() throws Exception {
        setStatus("Loading Realms...");
        realms = BedrockRealms.list();
        setStatus(realms.isEmpty() ? "No Realms found. Accept an invite?" : "Pick a Realm.");
        minecraft.execute(this::rebuildWidgets);
    }

    private void acceptInvite() {
        savedInvite = inviteField.getValue();
        work("invite", () -> {
            setStatus("Accepting invite...");
            BedrockRealms.acceptInvite(savedInvite);
            savedInvite = "";
            loadRealms();
        });
    }

    private void joinRealm(BedrockRealms.Realm r) {
        work("join", () -> {
            setStatus("Asking Realms where " + r.name() + " lives...");
            Object[] hp = BedrockRealms.join(r.id());
            // A Realm needs the translator to be signed in to Xbox too.
            BridgeManager.startAndConnect((String) hp[0], (Integer) hp[1],
                    BridgeManager.DEFAULT_BEDROCK_VERSION, true, this::setStatus, a -> Join.join(this, a));
        });
    }

    private void openViaProxy() {
        work("viaproxy-gui", () -> {
            setStatus("Opening ViaProxy. Add your Microsoft account in its Accounts tab, then close it.");
            BridgeManager.openViaProxyGui(this::setStatus);
        });
    }

    /** Safe to call from any thread. */
    private void setStatus(String text) {
        status = text;
        if (minecraft != null) minecraft.execute(() -> {
            if (statusLabel != null) statusLabel.set(status);
        });
    }

    @Override
    public void removed() {
        cancelled.set(true); // stop polling Microsoft if the screen is closed
    }

    @Override
    public void onClose() {
        minecraft.setScreenAndShow(parent);
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
