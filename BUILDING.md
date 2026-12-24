# Building Hollow

For everybody who wants to change Hollow. If you only want to play, take a finished file from the [front page](README.md).

| Folder | What it is |
| --- | --- |
| `client/` | The part inside of the game, a Fabric mod for Minecraft 1.21.11, 26.3 and 26.4.1. One source for all three; `//#if MC >= 260300` marks the differences. |
| `launcher/` | The launcher, made with Electron. `src/engine` does the work, `src/main` is the window, `src/ui` is what you see, `boot/` is the small starter: it keeps a game ready, and brings the sign-in from the Minecraft Launcher to those who want it that way. |
| `cafe/` | CafeLink, the plugin for Potato's Cafe (Paper 26.3). It has its own [guide](cafe/README.md) and its own version number, in `cafe/build.gradle`. |

## Build it

You need Java 25, Gradle 9.9 and Node 22.

```
cd client && gradle -Prelease :mc26_4:build :mc26_3:build :mc1_21_11:build
cd cafe && gradle build
cd launcher && npm ci && node build/build.mjs --release && node build/pack.mjs win mac
```

The downloads are in `launcher/out`. Both scripts bring [PortableMC](https://github.com/theorzr/portablemc) along, which does the
signing in. They download the files of its author once into `launcher/helper` (or the folder that `HELPER` names), and only take
them if their SHA-256 is the one in `launcher/src/engine/helper.js`. For a newer PortableMC, change the version and the hashes
there, and run the tests. `pack.mjs` also needs the Electron 45.8.2 files for each system in `launcher/electron`, or in
the folder that `ELECTRON` names, `makensis` (NSIS 3) for the Windows installer, and `rcodesign` for macOS (`RCODESIGN` names
the program).

The version number is in `client/gradle.properties`, `launcher/package.json` and `launcher/src/engine/net.js`. A test makes sure
they agree: `cd launcher && npm test`. On Linux, the tests also run the real PortableMC, against a stand-in for Microsoft that lives
in `launcher/test/microsoft.mjs`.

## Publish a new version

1. Raise the version number in the three files above and build everything.
2. Put the installer, both Mac files and the plugin into `downloads/`, in place of the old ones. GitHub takes files up to 100 MiB
   (104,857,600 bytes) there, and the installer is close to that.
3. Change the version in the download links in `README.md`, and in `hollow.json`. Every Hollow reads that file and then shows
   that a new version is out, so change it only together with the files.

If Potato's Cafe ever moves, change `cafe` in `hollow.json`. Every Hollow goes to the new address then, without a new download.

The old files stay in the history of the repository, so it grows by about 280 MB each time. It is large by now, so for the next version, use
[releases](https://github.com/POTATO3389/hollow-client/releases/new) instead: they take files up to 2 GB and leave the
history small.

Players install a new version over the old one. Their profiles, settings and worlds stay.

## If the server moves

The address of Potato's Cafe is in `launcher/src/engine/state.js` (`CAFE`) and in
`client/src/main/java/dev/hollow/cafe/Cafe.java` (`ADDRESS`). Change both, raise the version number and build again; the same
test makes sure they agree. Until everybody has the new version, players can enter the new address themselves: on the Potato's
Cafe page of the launcher, or of the menu inside of the game.

## A new Minecraft version

Copy `client/mc26_4` to a folder for the new version, change the versions in its `build.gradle`, add it to `client/settings.gradle`
and fix what no longer compiles. The launcher picks the new file up by itself. Until then the launcher starts the new version with
Fabric and the speed mods, just without Hollow inside of the game.

<a name="signing-in-without-the-minecraft-launcher"></a>

## An ID of Hollow's own

Mojang has to approve every launcher that signs people in. Until then PortableMC does it for Hollow, and people see its name on
the page of Microsoft. With an ID of its own, Hollow does not need PortableMC any more: the page says Hollow Client, and there is
no code. All of that is built in already and waits for an approved ID. Getting one is free, and only the owner of the project can
do it:

1. **Make an ID.** Go to [App registrations](https://portal.azure.com/#view/Microsoft_AAD_RegisteredApps/ApplicationsListBlade)
   in the Azure portal. A free Azure account asks for a phone number and a card, only to check who you are. Choose
   **New registration** and enter:
   - Name: `Hollow Client`
   - Supported account types: **Personal Microsoft accounts only**
   - Redirect URI: **Public client/native (mobile & desktop)**, `http://localhost`
2. **Allow it for programs.** On the page of the new app, open **Authentication**, set **Allow public client flows** to **Yes**
   and save.
3. **Try it once.** Copy the **Application (client) ID** from the **Overview** page into Hollow, under
   **Settings → Accounts → Client ID**, and press **Try it**. Sign in. Hollow then says that Mojang has not approved it yet. That
   is right: the ID has to be used once before somebody looks at it.
4. **Ask for approval** at <https://aka.ms/mce-reviewappid>. Choose the request for a new app ID, and enter both IDs from the
   **Overview** page (client and tenant). For the rest you can use this:
   - Application name: `Hollow Client`
   - Website: `https://github.com/POTATO3389/hollow-client`
   - What it is for:

     > Hollow Client is a free, open-source launcher for Minecraft: Java Edition on Windows and macOS, made for the players of a
     > small community server. Players choose a version, keep profiles and add mods from Modrinth, and Hollow starts the game.
     >
     > We ask for access to the Minecraft services API for one reason: players should be able to sign in with the Microsoft
     > account that owns their game. Hollow opens Microsoft's own page in the browser (authorization code with PKCE, or a device
     > code), checks that the account owns Minecraft: Java Edition, and starts the game. The tokens stay on the player's computer,
     > encrypted by the operating system, and are only sent to Microsoft, Xbox and Minecraft services. There is no offline mode
     > and there are no cheats. The source code is public.

5. **Wait for the answer** by email. It can take from a day to some weeks, and after a yes it can take another day until the ID
   works. Mojang can also say no; then everything stays as it is now.
6. **Switch it on for everybody.** Put the client ID between the empty quotes in [hollow.json](hollow.json), after `clientId`.
   Every Hollow reads that file when it opens. From then on, new sign-ins go through it. Who is signed in already stays signed
   in, and nobody needs a new version for this.

The client ID is not a secret. If Mojang ever refuses it, Hollow goes back to PortableMC by itself.
