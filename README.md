# GALLIUM

<img src="logo/gallium.svg" width="128" align="right" alt="Gallium logo: a purple and a green monster talking, with a translator arrow between them, standing on a computer">

Play Minecraft **Java** on Minecraft **Bedrock** servers and Bedrock Realms.

A Fabric client mod for **Minecraft 1.21 up to 26.4.1** (the newest release). Made by yeeboein. MIT license.

There is **one jar per Minecraft version** (for example `gallium-0.1.0+mc1.21.4.jar`). Pick the one that matches your game.
Minecraft 1.21.x needs Java 21. Minecraft 26.x needs Java 25 (that is Minecraft's own requirement).

> **Honest status:** the mod **compiles** against every version listed below (I built all 19 of them), but it has
> **never been run in Minecraft**, and the web calls (Microsoft, Xbox, Realms, ViaProxy download) have never been
> run against the real servers. See [What is untested](#what-is-untested) before you trust anything here.

## How it works (the short version)

Java and Bedrock speak different network languages. So we put a translator in the middle:

```
Java game  <->  Gallium translator on your PC  <->  Bedrock server / Realm
```

- The translator is **[ViaProxy](https://github.com/ViaVersion/ViaProxy)** with the **ViaBedrock** part inside it. I did not write a translator. ViaProxy does the hard work.
- Gallium downloads the ViaProxy jar once into `.minecraft/gallium/`.
- When you press Connect, Gallium starts ViaProxy on a free local port (like `127.0.0.1:53211`), waits for it to be ready, then tells Minecraft to join that address. Minecraft thinks it is joining a normal Java server.
- When you close the game, Gallium stops ViaProxy.

## How to use it

1. Install Fabric Loader and Fabric API for your Minecraft version. Put the matching `gallium-0.1.0+mc<version>.jar` in your `mods` folder.
2. Open **Multiplayer**. Press **Gallium Bedrock** (top-left). A menu opens with:
   - **Bedrock server**: type the address (port defaults to `19132`) and press **Connect**.
   - **Bedrock Realm**: see below.
   - **Friends' games**: greyed out. See [Worlds](#what-about-worlds-lan-and-friends-games).
3. The first time, Gallium downloads ViaProxy (this takes a moment).

### Realms

1. Choose **Bedrock Realm**, then **Sign in**.
2. Gallium copies a code to your clipboard and opens a Microsoft page. Paste the code there.
3. Press a Realm to join it.
4. Got an invite? Paste the `realms.gg` link (or just the code at the end) into the box and press **Accept invite**. Your Realm list refreshes.

**Important:** to enter a Realm, the translator itself must also be signed in.
Gallium starts ViaProxy with `--auth-method account --minecraft-account-index 0`, which uses the first account in
**ViaProxy's own account list**. So once, press **Add Bedrock account in ViaProxy**. ViaProxy's window opens. In its
*Accounts* tab add a **Bedrock Account** (not "Microsoft Account": that one is for Java Realms), then close the window.
ViaProxy has its own Realms support for Bedrock accounts, which is why this is the route I follow.

Some Realms are not reached by a plain address but over **NetherNet** (Xbox-routed). Gallium reads the Realm's
`networkProtocol` and gives ViaProxy the matching `nethernet-xbox://` address, the same way ViaProxy's own Realms tab does.

## What about worlds, LAN and friends' games?

Short answer: **Realms and dedicated servers are the realistic targets. A friend's own world is not something Gallium can do yet.**

What I found by reading ViaProxy's source:

- **Realms:** ViaProxy has Bedrock Realms support built in (Bedrock accounts, plain and NetherNet Realms).
- **LAN worlds:** ViaProxy accepts the address form `nethernet-lan://<host-ip>` (default port `7551`). In Gallium's server screen
  you can type that, for example `nethernet-lan://192.168.1.20`, to try a Bedrock world open on your local network.
  **Untested.** It may need that world to be visible and reachable from your PC.
- **Friends' games over Xbox Live:** ViaProxy accepts `nethernet-xbox://<id>` addresses, but I found **no friends list or session
  lookup** in ViaProxy. To list a friend's world, Gallium would have to look up Xbox Live sessions itself. I could not confirm
  how, so the **Friends' games** button is greyed out and does nothing.

## Supported Minecraft versions

| Family | Versions | Built against | Java |
|---|---|---|---|
| 1.21.x | 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11 | Yarn names | 21 |
| 26.x | 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4, 26.4.1 | Mojang names (no remapping) | 25 |

"Supported" here means **it compiles** for that version. I could not start Minecraft, so I have not seen it work on any of them.
The versions are listed in the `versions/` folder (one small file each).

Why two families: Minecraft 26.x changed a lot inside (new rendering code, no obfuscation), so the code that
touches Minecraft is written twice: `src/yarn` for 1.21.x and `src/mojmap` for 26.x. Everything else (ViaProxy, sign-in,
Realms) is shared in `src/main` and has no Minecraft code in it.

## Build it yourself

You need **JDK 25** and **Gradle 9.9 or newer** (no Gradle wrapper is checked in; I used Gradle 9.9.4). The 1.21.x jars are
still built for Java 21.

```bash
gradle build -Pmc=1.21.4
```

The jar appears in `build/libs/`. Change `-Pmc=` to any version from the table. To build all of them into `dist/`:

```bash
scripts/build-all.sh
```

### Automatic builds (GitHub Actions)

`.github/workflows/build.yml` builds every version in the table, one job each, on every push to `main` and on pull requests.
Each jar is saved as a build artifact. If you push a tag that starts with `v` (for example `v0.1.0`), it also creates a GitHub
release with all the jars attached. I wrote this workflow but **have not seen it run yet**; the first run on GitHub is its test.

## Make the logo again

```bash
python3 logo/generate_logo.py
```

Needs only Python's standard library. It writes `src/main/resources/assets/gallium/icon.png` and `logo/gallium.svg`.
The picture: a purple and a green monster talk to each other. Between their speech bubbles is a
cyan double arrow (the translator). They stand on a computer that shows a console.

## Security warnings

- **Your Microsoft login is stored unencrypted.** Gallium saves only a *refresh token*, in
  `.minecraft/gallium/auth.json`. Anyone who can read that file can act as you on Realms.
  Never share it. **Sign out** on the Realms screen deletes it.
- Gallium signs in using the public **Nintendo Switch app ID** (`00000000441cc96b`) that other Bedrock
  tools also use. **Microsoft could change or block this at any time**, and then sign-in will stop working.
- Gallium downloads and runs a jar from the ViaProxy GitHub releases. If GitHub provides a checksum, Gallium checks it.

## What I checked, and what I did not

**Checked** (by reading ViaProxy / ViaBedrock source code on GitHub):

- ViaProxy's command-line flags are `--bind-address`, `--backend-address`, `--backend-version`,
  `--auth-method none|account` and `--minecraft-account-index`. (`--target-address` and
  `--target-version` also exist as hidden aliases, so the names in my first plan work too.)
- ViaBedrock names its version `Bedrock <version>`. In the source I read, that is `Bedrock 1.26.70`.
  ViaBedrock supports **one** Bedrock version at a time, so if a server runs a different version it will
  probably refuse you. Check what your ViaProxy supports with `java -jar ViaProxy.jar cli --list-versions`
  and type that into the version field if it differs.
- ViaProxy's own README says Bedrock support is work in progress and many features are missing.
- ViaProxy's account list is set up in its own GUI (`auth-method account` uses it). It has a separate **Bedrock Account** type.
- ViaProxy has its own Bedrock Realms code. The Realms API calls match the MinecraftAuth library ViaProxy uses:
  host `pocket.realms.minecraft.net`, `GET /worlds`, `GET /worlds/{id}/join`, `POST /invites/v1/link/accept/{code}`,
  with `Authorization` and `Client-Version` headers. So the invite endpoint you asked me to check is the right one.
- The join answer contains `address` and `networkProtocol` (`DEFAULT`, `NETHERNET` or `NETHERNET_JSONRPC`).
- ViaProxy understands `nethernet-lan://`, `nethernet-xbox://` and `nethernet-xbox-json-rpc://` addresses.

## What is untested

- **Nothing was run.** It builds for all 19 versions, and that is all I can claim. Compiling for a version does not
  prove it loads there: a jar is tied to that exact Minecraft version, and I never started any of them. I never started Minecraft with it, so the
  button, the screens, and joining through `ConnectScreen` are unverified at runtime. I also never started
  ViaProxy, so the command line was checked against its source code only, not by running it.
- The Realms endpoints now match ViaProxy's library, but I have **never called them**. The Microsoft -> Xbox -> XSTS sign-in
  chain is still from memory. Neither has been run against the real servers.
- The NetherNet handling, `nethernet-lan://` worlds, and whether a Bedrock Account added in ViaProxy is picked up by
  `--minecraft-account-index 0` are all untested.
- I did not verify the exact file name of the ViaProxy release jar. Gallium takes the first `.jar`
  asset that is not a sources/javadoc jar. If that is wrong, download ViaProxy yourself and save it as
  `.minecraft/gallium/ViaProxy.jar`.

## Known limits

- **ViaBedrock is experimental.** Some blocks and mobs may look wrong.
- **Skins, name tags and small animations** (arm swing, sneaking, riding) may not convert well between
  Java and Bedrock. Optional extra mods that ViaBedrock's README suggests for skins:
  [BedrockSkinUtility](https://github.com/Camotoy/BedrockSkinUtility) and
  [ViaBedrockUtility](https://github.com/Oryxel/ViaBedrockUtility). I have not tried them with Gallium.
- **Realms need a Bedrock Account added in ViaProxy too** (see above). Whether that works smoothly is unconfirmed.
- **Friends' games are not supported** (the menu entry is greyed out). A world on your own network might work through
  `nethernet-lan://`, but that is untested.
- **One account cannot be in the same Realm twice.** If you use two accounts, the second must be invited.
- The Realms screen only shows as many Realms as fit on screen. There is no scrolling yet.
- Bedrock servers that require Xbox sign-in need the **Use Xbox account in translator** switch ON
  (and an account added in ViaProxy).

## Out of scope

Mirroring one account's screen onto another is not part of this mod. If you need that later, the closest
option is Bedrock's `/camera` command, which needs cheats or operator rights.

## Files

| Path | What it does |
|---|---|
| `Gallium`, `Browser` | Shared paths/logger; opens the sign-in web page |
| `GalliumClient` (per family) | Adds the button; stops the translator on exit |
| `bridge/ViaProxyInstaller` | Downloads ViaProxy once |
| `bridge/BridgeManager` | Starts/stops ViaProxy, then joins `127.0.0.1:PORT` |
| `auth/MicrosoftAuth` | Microsoft device-code sign-in and token chain |
| `realms/BedrockRealms` | Realms list, join and invite |
| `screen/BedrockMenuScreen` | The first menu: server, Realm, friends' games (written once per family) |
| `screen/BedrockConnectScreen` | The server screen (written once per family) |
| `screen/RealmsScreen` | The Realms screen (written once per family) |
| `screen/Join` | Tells Minecraft to join `127.0.0.1:PORT` (written once per family) |
