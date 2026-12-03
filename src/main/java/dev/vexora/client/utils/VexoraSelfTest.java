/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.utils;

import com.mojang.blaze3d.platform.NativeImage;
import dev.vexora.client.VexoraClient;
import dev.vexora.client.events.game.GameJoinedEvent;
import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.commands.Commands;
import dev.vexora.client.gui.GuiThemes;
import dev.vexora.client.gui.tabs.Tabs;
import dev.vexora.client.gui.tabs.builtin.SeedXrayTab;
import dev.vexora.client.systems.config.Config;
import dev.vexora.client.systems.modules.Modules;
import dev.vexora.client.systems.modules.render.seedxray.OreCategory;
import dev.vexora.client.systems.modules.render.seedxray.OreFilter;
import dev.vexora.client.systems.modules.render.seedxray.SeedXray;
import dev.vexora.client.utils.files.SharedWorldData;
import dev.vexora.client.utils.player.PlayerUtils;
import dev.vexora.client.utils.world.Dimension;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Stream;

import static dev.vexora.client.VexoraClient.mc;

/**
 * Automatic in-game check, only active with {@code -Dvexora.selftest=true}. It joins nothing by itself: start the game with
 * a singleplayer world (quick play). It then tests the seed auto-detection, compares the ore prediction with the real
 * blocks of the world, and takes screenshots to check that the HUD and the menu watermark really draw something. Results go
 * to the log lines starting with {@code [VEXORA-TEST]} and to {@code vexora-client/selftest.txt}.
 */
public final class VexoraSelfTest {
    private enum Phase {
        WAIT_WORLD, AUTO_DETECT, SIMULATE, GROUND_TRUTH, WIDE_RADIUS,
        SHOT_HUD_ON, SHOT_HUD_OFF, SHOT_PAUSE_OFF, SHOT_PAUSE_ON, SHOT_OPTIONS_OFF, SHOT_OPTIONS_ON, SHOT_TAB, SHOT_GUI, NETHER_GO, NETHER_SIM, NETHER_BACK, FINISH
    }

    private static final int SIMULATE_TIMEOUT_TICKS = 20 * 240;
    private static final int AUTO_DETECT_TIMEOUT_TICKS = 20 * 20;

    private final List<String> report = new ArrayList<>();
    private Phase phase = Phase.WAIT_WORLD;
    private int phaseTicks;
    private int worldTicks;
    private volatile int[] lastShot;
    private volatile int shotWidth;
    private volatile int shotHeight;
    private int[] hudOn;
    private int[] hudOff;
    private int[] pauseOff;
    private int[] pauseOn;
    private int[] optionsOff;
    private boolean shotRequested;
    private int resolvedAt = -1;
    private static boolean exitWhenDone;

    private static String readFlag(File flag) {
        try {
            return Files.readString(flag.toPath());
        } catch (IOException e) {
            return "";
        }
    }

    public static void installIfRequested() {
        File flag = new File(VexoraClient.FOLDER, "run-selftest");
        boolean requested = Boolean.getBoolean("vexora.selftest") || flag.exists();
        if (!requested) return;
        exitWhenDone = Boolean.getBoolean("vexora.selftest.exit") || (flag.exists() && readFlag(flag).contains("exit"));
        flag.delete();
        VexoraClient.EVENT_BUS.subscribe(new VexoraSelfTest());
        VexoraClient.LOG.info("[VEXORA-TEST] self test installed");
    }

    private void log(String line) {
        report.add(line);
        VexoraClient.LOG.info("[VEXORA-TEST] {}", line);
    }

    @EventHandler
    private void onJoin(GameJoinedEvent event) {
        worldTicks = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.level == null || mc.player == null || phase == null) return;

        worldTicks++;
        phaseTicks++;
        SeedXray module = Modules.get().get(SeedXray.class);

        switch (phase) {
            case WAIT_WORLD -> {
                if (worldTicks < 100) return;
                mc.options.pauseOnLostFocus = false;
                log("world ready: singleplayer=" + mc.isLocalServer() + ", dimension=" + mc.level.dimension().identifier());
                if (module.isActive()) module.disable();
                module.clearSeedForTest();
                SeedXray.setLocalAutoDetectTest(true);
                module.enable();
                next(Phase.AUTO_DETECT);
            }
            case AUTO_DETECT -> {
                if (phaseTicks % 40 == 0) log("auto-detect: state=" + module.autoStateName() + ", status=" + module.getInfoString() + ", seed=" + module.activeSeedValue() + ", seedText='" + module.seedText() + "'");

                boolean resolved = "DONE".equals(module.autoStateName());
                if (resolved && resolvedAt < 0) resolvedAt = phaseTicks;
                if ((resolved && phaseTicks >= resolvedAt + 10) || phaseTicks >= AUTO_DETECT_TIMEOUT_TICKS) {
                    Long found = module.activeSeedValue();
                    Long real = mc.getSingleplayerServer() != null ? mc.getSingleplayerServer().overworld().getSeed() : null;
                    log("auto-detect result: state=" + module.autoStateName() + ", detected=" + found + ", real=" + real + ", match=" + (found != null && found.equals(real)));
                    module.disable();
                    SeedXray.setLocalAutoDetectTest(false);
                    module.enable();
                    next(Phase.SIMULATE);
                }
            }
            case SIMULATE -> {
                SeedXray.HudSnapshot snapshot = module.snapshot();
                if (phaseTicks % 100 == 0) log("simulating: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady() + ", queued=" + snapshot.chunksPending());

                boolean enough = snapshot.chunksReady() >= 60 && snapshot.chunksPending() == 0;
                if (enough || phaseTicks >= SIMULATE_TIMEOUT_TICKS) {
                    log("simulation finished: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady() + ", marks by material=" + snapshot.counts());
                    next(Phase.GROUND_TRUTH);
                }
            }
            case GROUND_TRUTH -> {
                long start = System.nanoTime();
                for (String line : module.groundTruthReport()) log("ground truth: " + line);
                log("ground truth computed in " + (System.nanoTime() - start) / 1_000_000 + " ms");
                int fullRadius = module.radius();
                module.setRadius(SeedXray.MIN_RADIUS);
                module.refreshNow();
                int narrowMarks = module.snapshot().counts().values().stream().mapToInt(Integer::intValue).sum();
                module.setRadius(fullRadius);
                List<OreCategory> switchedOn = Arrays.stream(OreCategory.values()).filter(module::isMaterialEnabled).toList();
                module.applyPreset(OreFilter.ALL);
                long refreshStart = System.nanoTime();
                module.refreshNow();
                log("refresh with every material at radius " + fullRadius + ": " + (System.nanoTime() - refreshStart) / 1_000_000 + " ms");
                for (OreCategory category : OreCategory.values()) module.setMaterialEnabled(category, switchedOn.contains(category));
                int wideMarks = module.snapshot().counts().values().stream().mapToInt(Integer::intValue).sum();
                log("radius: " + narrowMarks + " marks at radius " + SeedXray.MIN_RADIUS + ", " + wideMarks + " at radius " + fullRadius + " -> " + (narrowMarks < wideMarks ? "FOLLOWS THE SLIDER" : "NO CHANGE"));
                for (String command : new String[]{"seed", "ores diamante", "ores ancient debris", "ores debris", "ores nether", "ores quarzo", "ores diam", "ores nonsense"}) {
                    try {
                        Commands.dispatch(command);
                    } catch (Exception e) {
                        log("command ." + command + " threw " + e);
                    }
                }
                checkSeedAnswer();
                checkNearest(module);
                checkMinedMark(module);
                originalRadius = module.radius();
                originalRenderDistance = mc.options.renderDistance().get();
                mc.options.renderDistance().set(Math.max(originalRenderDistance, SeedXray.MAX_RADIUS + 2));
                mc.options.broadcastOptions();
                module.setRadius(SeedXray.MAX_RADIUS);
                next(Phase.WIDE_RADIUS);
            }
            case WIDE_RADIUS -> {
                SeedXray.HudSnapshot snapshot = module.snapshot();
                if (phaseTicks % 200 == 0) log("wide radius: chunks=" + snapshot.chunksReady() + ", queued=" + snapshot.chunksPending());

                if (snapshot.chunksPending() > 0) idleSince = phaseTicks;
                boolean settled = phaseTicks - idleSince >= 200;
                if (settled || phaseTicks >= SIMULATE_TIMEOUT_TICKS) {
                    measureRefresh(module);
                    module.setRadius(originalRadius);
                    mc.options.renderDistance().set(originalRenderDistance);
                    mc.options.broadcastOptions();
                    next(Phase.SHOT_HUD_ON);
                }
            }
            case SHOT_HUD_ON -> {
                if (phaseTicks == 20) shoot("hud-on");
                if (shotReady()) {
                    hudOn = take();
                    module.disable();
                    next(Phase.SHOT_HUD_OFF);
                }
            }
            case SHOT_HUD_OFF -> {
                if (phaseTicks == 20) shoot("hud-off");
                if (shotReady()) {
                    hudOff = take();
                    log("hud: pixels that changed in the top-left area when the module turns on: " + diff(hudOn, hudOff, 0.0, 0.0, 0.32, 0.5));
                    Config.get().menuWatermark.set(false);
                    mc.gui.setScreen(new PauseScreen(true));
                    next(Phase.SHOT_PAUSE_OFF);
                }
            }
            case SHOT_PAUSE_OFF -> {
                if (phaseTicks == 20) shoot("pause-watermark-off");
                if (shotReady()) {
                    pauseOff = take();
                    Config.get().menuWatermark.set(true);
                    next(Phase.SHOT_PAUSE_ON);
                }
            }
            case SHOT_PAUSE_ON -> {
                if (phaseTicks == 20) shoot("pause-watermark-on");
                if (shotReady()) {
                    pauseOn = take();
                    log("watermark on the game menu (large, centred): pixels that changed in the centre area: " + diff(pauseOn, pauseOff, 0.2, 0.05, 0.8, 0.95));
                    Config.get().menuWatermark.set(false);
                    mc.gui.setScreen(new OptionsScreen(new PauseScreen(true), mc.options));
                    next(Phase.SHOT_OPTIONS_OFF);
                }
            }
            case SHOT_OPTIONS_OFF -> {
                if (phaseTicks == 20) shoot("options-watermark-off");
                if (shotReady()) {
                    optionsOff = take();
                    Config.get().menuWatermark.set(true);
                    next(Phase.SHOT_OPTIONS_ON);
                }
            }
            case SHOT_OPTIONS_ON -> {
                if (phaseTicks == 20) shoot("options-watermark-on");
                if (shotReady()) {
                    int[] optionsOn = take();
                    log("watermark on options: pixels that changed in the centre area: " + diff(optionsOn, optionsOff, 0.25, 0.2, 0.75, 0.8));
                    Tabs.get(SeedXrayTab.class).openScreen(GuiThemes.get());
                    log("seed xray tab opened");
                    next(Phase.SHOT_TAB);
                }
            }
            case SHOT_TAB -> {
                if (phaseTicks == 20) shoot("seed-xray-tab");
                if (shotReady()) {
                    int[] tabShot = take();
                    log("seed xray tab: screenshot taken, " + tabShot.length + " pixels");
                    mc.gui.setScreen(null);
                    next(Phase.SHOT_GUI);
                }
            }            case SHOT_GUI -> {
                if (phaseTicks == 2) {
                    log("font in use: " + Config.get().font.get());
                    GuiThemes.get();
                    Tabs.get().getFirst().openScreen(GuiThemes.get());
                }
                if (phaseTicks == 50) shoot("gui-backdrop");
                if (shotReady()) {
                    int[] guiShot = take();
                    log("gui backdrop: pixels that differ from the plain world view: " + diff(guiShot, hudOff, 0.0, 0.0, 1.0, 1.0));
                    log("gui backdrop: corner brightness (top-left, bottom-right) = " + brightness(guiShot, 0.02, 0.02) + ", " + brightness(guiShot, 0.97, 0.97) + " versus the world " + brightness(hudOff, 0.02, 0.02) + ", " + brightness(hudOff, 0.97, 0.97));
                    mc.gui.setScreen(null);
                    next(Phase.NETHER_GO);
                }
            }            case NETHER_GO -> {
                if (mc.getSingleplayerServer() == null) {
                    log("nether: skipped, not a singleplayer world");
                    next(Phase.FINISH);
                    return;
                }
                originalMode = mc.gameMode.getPlayerMode().getName();
                originalX = mc.player.getX();
                originalY = mc.player.getY();
                originalZ = mc.player.getZ();
                runServerCommand("gamemode spectator @a");
                runServerCommand("execute in minecraft:the_nether run tp @a 0 70 0");
                log("nether: teleporting (spectator, so the test cannot hurt the player)");
                next(Phase.NETHER_SIM);
            }
            case NETHER_SIM -> {
                if (PlayerUtils.getDimension() != Dimension.Nether) {
                    if (phaseTicks > 20 * 30) {
                        log("nether: the teleport did not happen");
                        next(Phase.NETHER_BACK);
                    }
                    return;
                }

                if (!module.isActive()) {
                    module.enable();
                    phaseTicks = 0;
                    return;
                }

                SeedXray.HudSnapshot snapshot = module.snapshot();
                if (phaseTicks % 100 == 0) log("nether: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady() + ", queued=" + snapshot.chunksPending());

                boolean enough = snapshot.chunksReady() >= 60 && snapshot.chunksPending() == 0;
                if (enough || phaseTicks >= SIMULATE_TIMEOUT_TICKS) {
                    log("nether: simulation finished: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady());
                    for (String line : module.groundTruthReport()) log("nether ground truth: " + line);
                    module.refreshNow(); // the simulation can finish before the first periodic refresh
                    log("nether: marks by material=" + module.snapshot().counts());
                    for (String command : new String[]{"ores debris", "ores quarzo"}) {
                        try {
                            Commands.dispatch(command);
                        } catch (Exception e) {
                            log("command ." + command + " threw " + e);
                        }
                    }
                    next(Phase.NETHER_BACK);
                }
            }
            case NETHER_BACK -> {
                module.disable();
                runServerCommand("execute in minecraft:overworld run tp @a " + originalX + " " + originalY + " " + originalZ);
                runServerCommand("gamemode " + originalMode + " @a");
                log("nether: player restored to " + originalMode + " in the overworld");
                next(Phase.FINISH);
            }
            case FINISH -> {
                checkSeedPerWorld(module);
                checkWorldDataCopy();
                log("DONE");
                try {
                    File file = new File(VexoraClient.FOLDER, "selftest.txt");
                    Files.write(file.toPath(), report);
                } catch (IOException e) {
                    VexoraClient.LOG.error("[VEXORA-TEST] could not write the report", e);
                }
                if (exitWhenDone) mc.stop();
                phase = null;
            }
            default -> {
            }
        }
    }

    /** Only the vanilla /seed answer may set the seed: a chat line that merely contains it must not. */
    private void checkSeedAnswer() {
        Component vanilla = Component.translatable("commands.seed.success", ComponentUtils.copyOnClickText("-42"));
        boolean accepted = SeedXray.seedAnswer(vanilla).equals(OptionalLong.of(-42))
            && SeedXray.seedAnswer(Component.literal("Seed: [123]")).equals(OptionalLong.of(123));
        boolean refused = SeedXray.seedAnswer(Component.literal("<Steve> Seed: [123]")).isEmpty()
            && SeedXray.seedAnswer(Component.literal("my seed is [123]")).isEmpty();
        log("seed answer: vanilla accepted=" + accepted + ", chat refused=" + refused);
    }

    /** The tab lists only switched-on materials, and no block is listed twice. */
    private void checkNearest(SeedXray module) {
        List<SeedXray.NearbyOre> shown = module.nearestShown(500);
        List<SeedXray.NearbyOre> every = module.nearest(null, 500);
        boolean onlyShown = shown.stream().allMatch(ore -> module.isMaterialEnabled(ore.category()));
        boolean unique = every.stream().map(SeedXray.NearbyOre::pos).distinct().count() == every.size();
        log("nearest: " + shown.size() + " of switched-on materials only=" + onlyShown + ", " + every.size() + " of all without repeats=" + unique);
    }

    /** A mined ore must leave the marks at the next refresh, without waiting for the chunk's turn to be checked. */
    private void checkMinedMark(SeedXray module) {
        SeedXray.NearbyOre ore = module.nearestShown(500).stream().filter(found -> !found.visible()).findFirst().orElse(null);
        if (ore == null) {
            log("mined ore: no hidden ore to mine");
            return;
        }

        module.refreshNow();
        int before = module.snapshot().counts().getOrDefault(ore.category(), 0);
        BlockState original = mc.level.getBlockState(ore.pos());
        mc.level.setBlock(ore.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        module.refreshNow();
        int after = module.snapshot().counts().getOrDefault(ore.category(), 0);
        mc.level.setBlock(ore.pos(), original, Block.UPDATE_ALL);
        log("mined ore: " + before + " marks before, " + after + " after -> " + (after < before ? "MARK GONE" : "STILL MARKED"));
    }

    /** Worlds that shared the "minecraft" files get a copy each; own files, originals and later worlds are left alone. */
    private void checkWorldDataCopy() {
        try {
            Path root = Files.createTempDirectory("vexora-world-data");
            Path client = root.resolve("client");
            Path saves = root.resolve("saves");
            Files.createDirectories(saves.resolve("First World"));
            Files.createDirectories(saves.resolve("Second"));
            Path waypoints = Files.createDirectories(client.resolve("waypoints"));
            Path stashes = Files.createDirectories(client.resolve("stashes").resolve("minecraft"));
            Files.writeString(waypoints.resolve("minecraft.nbt"), "shared");
            Files.writeString(waypoints.resolve("Second.nbt"), "own");
            Files.writeString(stashes.resolve("stashes.json"), "[]");
            Path profile = Files.createDirectories(client.resolve("profiles").resolve("pvp"));
            Files.writeString(profile.resolve("minecraft.nbt"), "profile");

            SharedWorldData.copyToWorlds(client, saves);
            Files.createDirectories(saves.resolve("Later"));
            SharedWorldData.copyToWorlds(client, saves);

            boolean copied = Files.readString(waypoints.resolve("First_World.nbt")).equals("shared")
                && Files.exists(client.resolve("stashes").resolve("First_World").resolve("stashes.json"))
                && Files.readString(profile.resolve("First_World.nbt")).equals("profile");
            boolean kept = Files.readString(waypoints.resolve("Second.nbt")).equals("own")
                && Files.readString(waypoints.resolve("minecraft.nbt")).equals("shared");
            boolean laterEmpty = !Files.exists(waypoints.resolve("Later.nbt"));
            log("world data: copied=" + copied + ", own and shared files kept=" + kept + ", later world empty=" + laterEmpty);

            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        } catch (IOException e) {
            log("world data: check threw " + e);
        }
    }

    /** Cost of the marks with every material at the largest radius: reading all blocks at once, against a normal refresh. */
    private void measureRefresh(SeedXray module) {
        List<OreCategory> switchedOn = Arrays.stream(OreCategory.values()).filter(module::isMaterialEnabled).toList();
        module.applyPreset(OreFilter.ALL);
        module.forgetChecksForTest();
        long start = System.nanoTime();
        module.refreshNow();
        long full = System.nanoTime() - start;
        start = System.nanoTime();
        for (int i = 0; i < 10; i++) module.refreshNow();
        long normal = (System.nanoTime() - start) / 10;
        int marks = module.snapshot().counts().values().stream().mapToInt(Integer::intValue).sum();
        log("radius " + SeedXray.MAX_RADIUS + ", every material: chunks=" + module.snapshot().chunksReady() + ", marks=" + marks
            + ", refresh reading every block=" + full / 1_000_000 + " ms, normal refresh=" + normal / 1_000_000 + " ms, block checks per tick about " + full / 20 / 100_000 / 10.0 + " ms");
        for (OreCategory category : OreCategory.values()) module.setMaterialEnabled(category, switchedOn.contains(category));
    }

    /** The setting holds another world's seed: activating the module must put this world's own seed back. */
    private void checkSeedPerWorld(SeedXray module) {
        boolean wasActive = module.isActive();
        if (wasActive) module.disable();
        module.enable();
        String own = module.seedText();
        module.disable();
        module.holdForeignSeedForTest("12345");
        log("name of this world: " + Utils.getWorldName());
        module.enable();
        log("seed per world: own='" + own + "', after another world='" + module.seedText() + "' -> " + (own.equals(module.seedText()) ? "RESTORED" : "WRONG"));
        checkOldConfig(module);
        if (!wasActive) module.disable();
    }

    /** A config without the world of the seed, whose seed is saved for another world, must not hand it to this one. */
    private void checkOldConfig(SeedXray module) {
        CompoundTag saved = module.toTag();
        module.disable();
        String own = module.seedText();
        module.holdForeignSeedForTest("12345");
        CompoundTag old = module.toTag();
        old.remove("seedWorld");
        CompoundTag seeds = new CompoundTag();
        seeds.putString("selftest-old-world", "12345");
        old.put("serverSeeds", seeds);
        module.fromTag(old);
        module.enable();
        String after = module.seedText();
        log("config from an older build: seed here after loading='" + after + "' -> " + (after.equals("12345") ? "WRONG" : "KEPT TO ITS WORLD"));
        module.disable();
        module.fromTag(saved);
        log("config restored: seed='" + module.seedText() + "', was '" + own + "'");
    }

    private int originalRadius;
    private int originalRenderDistance;
    private int idleSince;
    private String originalMode = "survival";
    private double originalX;
    private double originalY;
    private double originalZ;

    private void runServerCommand(String command) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
    }
    private int brightness(int[] shot, double fx, double fy) {
        if (shot.length == 0) return -1;
        int x = (int) (shotWidth * fx);
        int y = (int) (shotHeight * fy);
        int p = shot[y * shotWidth + x];
        return (((p >> 16) & 255) + ((p >> 8) & 255) + (p & 255)) / 3;
    }
    private void next(Phase newPhase) {
        phase = newPhase;
        phaseTicks = 0;
        lastShot = null;
        shotRequested = false;
    }

    private void shoot(String name) {
        if (shotRequested) return;
        shotRequested = true;
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (NativeImage copy = image) {
                shotWidth = copy.getWidth();
                shotHeight = copy.getHeight();
                File dir = new File(VexoraClient.FOLDER, "selftest");
                dir.mkdirs();
                copy.writeToFile(new File(dir, name + ".png"));
                lastShot = copy.makePixelArray();
            } catch (IOException e) {
                VexoraClient.LOG.error("[VEXORA-TEST] screenshot failed", e);
                lastShot = new int[0];
            }
        });
    }

    private boolean shotReady() {
        return lastShot != null;
    }

    private int[] take() {
        int[] shot = lastShot;
        lastShot = null;
        shotRequested = false;
        return shot == null ? new int[0] : shot;
    }

    /** Counts pixels that differ noticeably between two shots inside a region given as fractions of the width and height. */
    private String diff(int[] a, int[] b, double x0, double y0, double x1, double y1) {
        if (a.length == 0 || a.length != b.length) return "no data";

        int w = shotWidth;
        int h = shotHeight;
        int changed = 0;
        int total = 0;
        for (int y = (int) (h * y0); y < (int) (h * y1); y++) {
            for (int x = (int) (w * x0); x < (int) (w * x1); x++) {
                int i = y * w + x;
                int pa = a[i];
                int pb = b[i];
                int delta = Math.abs(((pa >> 16) & 255) - ((pb >> 16) & 255)) + Math.abs(((pa >> 8) & 255) - ((pb >> 8) & 255)) + Math.abs((pa & 255) - (pb & 255));
                total++;
                if (delta > 12) changed++;
            }
        }
        return "%d of %d (%.2f%%) -> %s".formatted(changed, total, total == 0 ? 0.0 : 100.0 * changed / total, changed > total / 200 ? "DRAWS" : "NOTHING VISIBLE");
    }
}
