# Vexora Client

A Fabric client for Minecraft **26.3**, based on [Meteor Client](https://github.com/MeteorDevelopment/meteor-client) and specialized in **X-ray**: it predicts ores from the world seed instead of reading the blocks the server sends.

Vexora is a standalone fork, not a Meteor addon. You do not need Meteor Client, and running both together is not supported. It keeps the upstream module set and adds **Seed XRay**, privacy changes and its own branding.

**[Download the latest release](https://github.com/mrdragon1-code/vexora-client/releases/latest)**

[![Join the Discord server](https://img.shields.io/badge/Discord-Join%20the%20server-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/VZaTYw5uN6)

## Install

1. Create a Fabric profile for Minecraft 26.3 (Fabric Loader 0.19.5 or newer, Java 25).
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for 26.3 and the Vexora jar from the release into the `mods` folder.
3. In game, press **Right Shift** to open the GUI and go to the **Seed XRay** tab. The Discord icon at the end of the top bar opens the server.

## Seed XRay

Servers with anti-xray (Paper engine modes, Orebfuscator) never send hidden ores to the client, so a normal X-ray cannot show them. Seed XRay does not read those blocks at all. It replays the game's own ore generation for every loaded chunk from the **world seed** and marks the result, in the Overworld and in the Nether.

It needs the world seed of the server (setting `seed`, remembered per server). In singleplayer the real seed is read automatically. On servers the client also tries to find it: seeds you already know, the answer to `/seed`, and a search of every 32-bit seed against the seed hash the server sends. A random 64-bit seed cannot be found this way.

The **Seed XRay tab** gathers everything in one page:

- on/off switch and the state of the seed;
- the seed box with *Set*, *Detect automatically* and *Forget seed*;
- a *Quick choice* drop-down with ready-made sets (All, Rare, Valuable, Metals, Nether, Ancient debris, Gold, Diamond);
- a radius slider (1 to 16 chunks);
- every material with its colour, live count and checkbox;
- the nearest predicted ores with coordinates.

The **Seed XRay HUD element** shows the seed check, simulation progress, marks per material and the nearest mark. An optional **proximity alert** tells you once in chat when a hidden diamond, emerald or ancient debris is close.

Commands:

| Command | What it does |
| --- | --- |
| `.seed`, `.seed <value>`, `.seed detect`, `.seed clear` | Show, set, detect or forget the seed |
| `.ores`, `.ores <material>` | List the nearest predicted ores |
| `.ores filter <set or materials>` | Choose what to show, e.g. `.ores filter debris gold` |
| `.discord` | Open the Vexora Discord server |

### Accuracy and limits

In one singleplayer test world the prediction found 97.8% of the real ores in the Overworld (99.0% of the predicted ones existed) and 98.8% in the Nether (99.6%). Other worlds and servers can differ.

- Feature order, decoration seeding, placement modifiers, math and vein rules come from the game's own classes; only the world access is replaced (`OreSimulator`).
- It uses the terrain the client already has and the vanilla worldgen registries. A server that changes worldgen with a datapack is not reproduced.
- Large noise-based copper and iron veins are reproduced by running the game's Overworld terrain pass (`VeinTerrain`, setting `simulate-veins`). Structures are not part of that pass.
- Vein overlaps across chunk borders depend on the order the server generated the chunks. This cannot be resolved from the client.
- **Seed check:** if the seed hash sent by the server equals the hash of your seed, the module shows `seed verified`. Otherwise it compares the ores next to air with the prediction and shows `seed ok`, `seed?` or `seed wrong` (a heuristic).
- A large radius needs more CPU and memory; the block checks are spread over the ticks.

## Privacy

- No requests to upstream servers: the online-player ping, the cape lists and the addon commit checks are removed.
- Discord Rich Presence is not switched on at first start.
- `server-spoof` is switched on at first start: client brand `vanilla`, and the `fabric` / `minecraft:register` channels are not sent.

## Build from source

Requires JDK 25.

```
./gradlew build            # jar in build/libs/
./gradlew verifyOreSim     # headless check of the simulator on a synthetic world
```

For an in-game check, create the file `vexora-client/run-selftest` in the game folder (write `exit` in it to close the game when done) and start a singleplayer world. The result is written to `vexora-client/selftest.txt`.

## Use it responsibly

Many servers forbid X-ray and modified clients. Check the rules of the server you play on.

## License

GPL-3.0, see `LICENSE`. Vexora Client is a modified version of Meteor Client by MineGame159, squidoodly, seasnail and the Meteor Development team, changed from December 2026 onwards. Source headers keep the original copyright notices. Bundled libraries, fonts and images are listed in [CREDITS.md](CREDITS.md).

Vexora Client is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft.
