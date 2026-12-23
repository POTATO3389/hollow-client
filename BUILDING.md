# Building Hollow

For everybody who wants to change Hollow. If you only want to play, take a finished file from the [front page](README.md).

| Folder | What it is |
| --- | --- |
| `client/` | The part inside of the game, a Fabric mod for Minecraft 1.21.11, 26.3 and 26.4.1. One source for all three; `//#if MC >= 260300` marks the differences. |
| `launcher/` | The launcher, made with Electron. `src/engine` does the work, `src/main` is the window, `src/ui` is what you see, `boot/` is the small starter that keeps a game ready. |
| `cafe/` | CafeLink, the plugin for Potato's Cafe (Paper 26.3). It has its own [guide](cafe/README.md) and its own version number, in `cafe/build.gradle`. |

## Build it

You need Java 25, Gradle 9.9 and Node 22.

```
cd client && gradle -Prelease :mc26_4:build :mc26_3:build :mc1_21_11:build
cd cafe && gradle build
cd launcher && npm ci && node build/build.mjs --release && node build/pack.mjs win mac
```

The downloads are in `launcher/out`. `pack.mjs` needs the Electron 45.8.2 files for each system in `launcher/electron`, or in
the folder that `ELECTRON` names, `makensis` (NSIS 3) for the Windows installer, and `rcodesign` for macOS (`RCODESIGN` names
the program).

The version number is in `client/gradle.properties`, `launcher/package.json` and `launcher/src/engine/net.js`. A test makes sure
they agree: `cd launcher && node --test test/unit.mjs`.

## Publish a new version

1. Raise the version number in the three files above and build everything.
2. Put the installer, both Mac files and the plugin into `downloads/`, in place of the old ones. GitHub takes files up to 100 MB
   there.
3. Change the version in the download links in `README.md`.

The old files stay in the history of the repository, so it grows by about 270 MB each time. After two or three versions, use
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

## Signing in directly

Mojang has to allow every launcher that signs in by itself. Make an app in Microsoft Entra, ask for access at
<https://aka.ms/mce-reviewappid>, and enter its client ID in the launcher's settings. Until then Hollow starts the game through
the official Minecraft Launcher.
