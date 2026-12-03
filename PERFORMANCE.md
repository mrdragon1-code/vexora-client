# Performance

## How to measure

With the game closed, put the jar in `mods`, create the file `vexora-client/run-benchmark` in the game folder (write `exit` in it to close the game at the end) and start a singleplayer world. Use a world you can spare: the player is put in spectator mode above one spot and turns once around during each run, with vertical sync and the frame limit off. Settings, modules and the player are put back afterwards; the world is left in clear weather, around noon. It takes about 13 minutes. Leave the PC alone meanwhile.

A run during which a screen opens, or the window is minimised or loses exclusive fullscreen, is started again.

Results are written to `vexora-client/bench` as text and CSV. Each scenario is run three times, 45 seconds each, and the median is reported. *1% low* is the frame rate of the slowest 1% of the frames taken together.

## With Lithium, BadOptimizations, ImmediatelyFast and More Culling, 3 December 2026 (partial)

Same PC and settings as the baseline below, with the four mods added. Discord was open in the background; during these runs it used about 2% of the video decoder.

| Render distance | Modules | Average FPS | 1% low | 0.1% low | 99th percentile frame |
|---|---|---|---|---|---|
| 12 | off | 269 (+6%) | 187 (+17%) | 141 (+22%) | 5.0 ms |

The other three scenarios are left out: from the middle of the second one the game was held at 10 FPS, which Minecraft does when its window is minimised or loses exclusive fullscreen. Heavy modules and 32 chunks are therefore not measured with the new mods. This is one session on one PC.

## Baseline, 3 December 2026

Vexora before those four mods were added (FerriteCore and spark bundled), Fabric API installed. Minecraft 26.3, Java 25, 1920x1080, AMD Ryzen 7 9700X, NVIDIA GeForce GTX 1650. *Heavy modules* are Seed XRay, ESP, Tracers, Nametags, Storage ESP and the HUD.

| Render distance | Modules | Average FPS | 1% low | 0.1% low | 99th percentile frame |
|---|---|---|---|---|---|
| 12 | off | 254 | 160 | 116 | 5.7 ms |
| 12 | heavy | 184 | 110 | 84 | 8.2 ms |
| 32 | off | 119 | 79 | 62 | 11.6 ms |
| 32 | heavy | 101 | 70 | 62 | 13.8 ms |

The averages of the three runs differ by less than 3%. No comparison with other clients or with plain Minecraft has been made.
