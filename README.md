# Vexora Client

Vexora Client is a Fabric utility client for Minecraft **26.3**, forked from [Meteor Client](https://github.com/MeteorDevelopment/meteor-client) (GPL-3.0). It keeps the upstream module set and adds **Seed XRay**, privacy changes, and its own branding.

## Seed XRay

Servers with anti-xray (Paper engine modes, Orebfuscator) never send hidden ores to the client, so a normal xray cannot show them. Seed XRay does not read those blocks at all. It replays the game's own ore generation for every loaded chunk from the **world seed** and marks the result, in the Overworld and in the Nether.

What it needs: the world seed of the server (module setting `seed`, remembered per server; in singleplayer the real seed is read automatically).

How it works, and what it cannot do:

- The feature order, decoration seeding, placement modifiers, math and vein rules come from the game's own classes in 26.3; only the world access is replaced (`OreSimulator`).
- It uses the terrain the client already has (caves, air exposure, biomes) and the vanilla built-in worldgen registries. A server that changes worldgen with a datapack is not reproduced.
- Large noise-based copper and iron veins are reproduced by running the game's own Overworld terrain pass (`VeinTerrain`, setting `simulate-veins`). Structures are not part of that pass.
- Vein overlaps across chunk borders depend on the order the server generated chunks; chunks are simulated independently. This cannot be resolved from the client.
- **Seed check:** servers send a hash of the world seed. If it equals the hash of the seed you entered the module shows `seed verified` (certain). Otherwise ores next to air, which servers always send for real, are compared with the prediction and shown as `seed ok 92%`, `seed? 50%` or `seed wrong 3%` (heuristic thresholds, uncalibrated). In singleplayer the real seed is used.

The **Seed XRay HUD element** (HUD editor, on by default while the module is active) shows the seed check, simulation progress, marks per material and the nearest mark.

The **Seed XRay tab** in the GUI top bar gathers it in one page: on/off, the seed box with *Set*, *Detect automatically* and *Forget seed*, every material with its colour, live count and switch, and the nearest predicted ores with coordinates.

Commands: `.seed` (state), `.seed <value>`, `.seed detect`, `.seed clear`; `.ores` and `.ores <material>` list the nearest predicted ores with distance and coordinates; `.discord` opens the invite set in the Config tab. The module also has an optional **proximity alert** that tells you once in chat when a hidden diamond, emerald or ancient debris is within a set distance.

Materials (coal, iron, copper, gold, redstone, lapis, diamond, emerald, nether gold, nether quartz, ancient debris) each have their own on/off switch and colour in the module's *Materials* group.

## Privacy

- No requests to upstream servers: the online-player ping, the cape lists and the addon commit checks are removed.
- Discord Rich Presence is no longer switched on at first start.
- `server-spoof` is switched on at first start: client brand `vanilla`, and the `fabric` / `minecraft:register` channels are not sent.

Remaining network use is user-initiated (Microsoft/Mojang login and profile lookups, name history lookups).

## Build

Requires JDK 25 (Gradle can provision it through the foojay resolver once Gradle itself runs on JDK 17+).

```
./gradlew build            # jar in build/libs/
./gradlew verifyOreSim     # headless smoke test of the simulator on a synthetic world
```

Install: put the jar from `build/libs/` into the `mods` folder of a Fabric 26.3 profile (Fabric Loader 0.19.5 or newer, Fabric API as pulled by the game profile).

## Checks

- `gradlew verifyOreSim` runs the simulator and the seed search on a synthetic world.
- In game, create the file `vexora-client/run-selftest` in the game folder (write `exit` in it to close the game when done) and start a singleplayer world. The client then tests the seed auto-detection through `/seed`, compares the ore prediction with the real blocks of the world, and screenshots the HUD and menu watermark, writing `vexora-client/selftest.txt`.

## License

GPL-3.0, see `LICENSE`. Source headers keep the original Meteor Development copyright notices; the distribution must stay GPL-3.0 and ship its source.

Discord: set the invite link in the Config tab (discord-invite), then use the .discord command.
