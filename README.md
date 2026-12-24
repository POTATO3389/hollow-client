# Hollow Client

A purple Minecraft launcher for Windows and Mac, with its own client inside of the game. Made for
[Potato's Cafe](#potatos-cafe), and good for every other server and for singleplayer, too.

![The home screen of Hollow inside of the game](docs/home.jpg)

## Download

| Your computer | File |
| --- | --- |
| Windows 10 or 11 | [Hollow-Client-1.2.0-Setup.exe](https://github.com/POTATO3389/hollow-client/raw/main/downloads/Hollow-Client-1.2.0-Setup.exe) |
| Mac with an M1 chip or newer | [Hollow-Client-1.2.0-Mac-Apple-silicon.tar.xz](https://github.com/POTATO3389/hollow-client/raw/main/downloads/Hollow-Client-1.2.0-Mac-Apple-silicon.tar.xz) |
| Older Mac with an Intel chip | [Hollow-Client-1.2.0-Mac-Intel.tar.xz](https://github.com/POTATO3389/hollow-client/raw/main/downloads/Hollow-Client-1.2.0-Mac-Intel.tar.xz) |

You only need Minecraft: Java Edition. Hollow brings everything else. A Mac needs macOS 13 or newer.

**The first time you open it,** your computer may warn you, because Hollow is not signed with a paid certificate.

- **Windows:** click **More info**, then **Run anyway**.
- **Mac:** double-click the file to unpack it, move Hollow Client into **Applications** and open it once. Then go to
  **System Settings → Privacy & Security** and click **Open Anyway**. If a double-click does not unpack the file, open
  **Terminal**, type `tar -xf` and a space, drag the file into the window and press Enter.

Hollow is brand new, and most of it has only been tried in tests so far. If something does not work, tell us under
[Issues](https://github.com/POTATO3389/hollow-client/issues).

## Play

Press **Play**, and Hollow starts Minecraft. You do not need the official Minecraft Launcher.

**The first time, you sign in.** Your browser opens a page from Microsoft, with a short code filled in already. Sign in with the
account that owns Minecraft, and agree. Then Hollow goes on by itself. It also keeps you signed in, so from then on, Play is one
click.

**That page says PortableMC,** and this is right. Mojang has to approve every launcher before it may sign people in, and Hollow
is not approved yet. [PortableMC](https://github.com/theorzr/portablemc) is a small open-source launcher that can already do it.
Hollow has it inside, just as its author has published it, and only for this part.

Only Microsoft sees your password. The key for your account stays on your computer, locked by your system. Under
**Settings → Accounts** you can sign out, or let the official Minecraft Launcher sign you in instead, about once a day. After an
update, a Mac may ask whether Hollow Client may use “Hollow Client Safe Storage”: that is the lock, so choose **Always Allow**.

## The launcher

![The launcher](docs/launcher.jpg)

- Every Minecraft version that Mojang lists, snapshots included.
- Mods, resource packs, shaders and mod packs from Modrinth, with one click.
- A profile for each way you play. Your worlds and packs are shared with the normal Minecraft.
- Speed mods from the start, and a game that is already loading while the launcher is open.

## Inside of the game

![The game with Hollow's display](docs/hud.jpg)

On Minecraft 1.21.11, 26.3 and 26.4.1 you also get the purple home screen, menus and inventories, and a menu full of features.
Press **Right Shift** to open it. Every other version starts without this part.

![Hollow's menu](docs/menu.jpg)

- **On your screen:** FPS, CPS, keystrokes, coordinates, compass, armour, potion effects, ping, server TPS and more. Move
  everything where you want it with **Edit HUD**.
- **For fights:** combo, reach display, cooldown rings, totem pops, TNT timer, cart timer, your own crosshair, hit colours,
  smooth crystals, anchors and elytra.
- **For your eyes:** zoom, free look, motion blur, menu blur, full brightness, block outline, time and weather.
- **For every day:** waypoints, better chat, toggle sprint, shulker preview, key search, streamer mode, no telemetry.

Hollow has no cheats. The reach display only measures, for example. A server can also forbid single features, and Hollow then
switches them off by itself.

## Potato's Cafe

The address `play.potato-smp.net` is built in, so the server is one click away in the launcher and on the home screen. On the
Cafe, Hollow also shows the chapters, candles and goals of the story.

**CafeLink** is the plugin that makes this work. It is only for the server, players do not need it:
[CafeLink-1.0.1.jar](https://github.com/POTATO3389/hollow-client/raw/main/downloads/CafeLink-1.0.1.jar), with
[its guide](cafe/README.md).

## For developers

[BUILDING.md](BUILDING.md) explains the folders and how to build everything. The code is under the [MIT licence](LICENSE).
Fonts, icons and libraries have their own licences, listed in [launcher/assets/licences.txt](launcher/assets/licences.txt).

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
