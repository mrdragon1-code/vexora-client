/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.utils.perf;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.events.game.GameLeftEvent;
import dev.vexora.client.events.render.Render3DEvent;
import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.systems.hud.Hud;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.systems.modules.Modules;
import dev.vexora.client.systems.modules.render.ESP;
import dev.vexora.client.systems.modules.render.Nametags;
import dev.vexora.client.systems.modules.render.StorageESP;
import dev.vexora.client.systems.modules.render.Tracers;
import dev.vexora.client.systems.modules.render.seedxray.SeedXray;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.InactivityFpsLimit;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

import static dev.vexora.client.VexoraClient.mc;

/**
 * Measures frame rates in the same scene every time, only when the file {@code vexora-client/run-benchmark} exists at start.
 * Start the game with a singleplayer world: the player is put in spectator mode above one spot and turns once around during
 * every run, with vertical sync and the frame limit off. Each scenario is measured three times and the median reported, in
 * {@code vexora-client/bench}. Settings, modules and the player are put back afterwards; the world is left in clear weather,
 * around noon.
 */
public final class VexoraBenchmark {
    private record Scenario(String name, int renderDistance, boolean heavy) {
    }

    private static final List<Scenario> SCENARIOS = List.of(
        new Scenario("modules off", 12, false),
        new Scenario("heavy modules", 12, true),
        new Scenario("modules off", 32, false),
        new Scenario("heavy modules", 32, true)
    );

    private static final List<Class<? extends Module>> HEAVY = List.of(SeedXray.class, ESP.class, Tracers.class, Nametags.class, StorageESP.class);

    private static final int RUNS = 3;
    private static final int FIRST_WARMUP_TICKS = 20 * 30;
    private static final int WARMUP_TICKS = 20 * 10;
    private static final int MEASURE_TICKS = 20 * 45;
    private static final long TURN_NANOS = MEASURE_TICKS * 50_000_000L;
    private static final float SPOT_X = 0.5f, SPOT_Y = 140, SPOT_Z = 0.5f, PITCH = 20;

    private final FrameTimes frames = new FrameTimes(1 << 19);
    private final List<FrameTimes.Summary> runs = new ArrayList<>();
    private final List<String> csv = new ArrayList<>();
    private final List<String> report = new ArrayList<>();
    private final boolean exitWhenDone;

    private boolean started;
    private boolean finished;
    private boolean measuring;
    private long measureStart;
    private int scenario;
    private int ticks;
    private Saved saved;

    /** What the benchmark changes, as it was before. */
    private record Saved(boolean vsync, int frameLimit, InactivityFpsLimit inactivity, int renderDistance, boolean pauseOnLostFocus,
                         boolean hud, List<Module> modules, String gameMode, String dimension, double x, double y, double z, float yaw, float pitch) {
    }

    private VexoraBenchmark(boolean exitWhenDone) {
        this.exitWhenDone = exitWhenDone;
    }

    public static void installIfRequested() {
        File flag = new File(VexoraClient.FOLDER, "run-benchmark");
        if (!flag.exists()) return;

        boolean exit = false;
        try {
            exit = Files.readString(flag.toPath()).contains("exit");
        } catch (IOException e) {
            VexoraClient.LOG.warn("[VEXORA-BENCH] could not read the flag file", e);
        }
        flag.delete();
        VexoraClient.EVENT_BUS.subscribe(new VexoraBenchmark(exit));
        VexoraClient.LOG.info("[VEXORA-BENCH] installed");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (finished || mc.level == null || mc.player == null) return;
        ticks++;

        if (!started) {
            if (ticks < 100) return;
            if (mc.getSingleplayerServer() == null) {
                log("not a singleplayer world, nothing measured");
                finish();
                return;
            }
            begin();
            return;
        }

        int warmup = runs.isEmpty() ? FIRST_WARMUP_TICKS : WARMUP_TICKS;

        // A screen over the game changes what is drawn and a minimised window is slowed down: start the run again afterwards
        if (mc.gui.screen() != null || mc.getWindow().isIconified()) {
            measuring = false;
            ticks = 0;
            return;
        }

        if (!measuring && ticks >= warmup) {
            frames.clear();
            measureStart = System.nanoTime();
            measuring = true;
            ticks = 0;
        } else if (measuring && ticks >= MEASURE_TICKS) {
            measuring = false;
            ticks = 0;
            endRun();
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!started || finished) return;

        long now = System.nanoTime();
        float turned = measuring ? (float) (360.0 * Math.min(now - measureStart, TURN_NANOS) / TURN_NANOS) : 0;
        mc.player.setYRot(turned);
        mc.player.setXRot(PITCH);
        if (measuring) frames.frame(now);
    }

    /** Before the systems save and the modules let go, so that they see everything as it was. */
    @EventHandler(priority = EventPriority.HIGHEST)
    private void onLeft(GameLeftEvent event) {
        if (finished) return;

        log("stopped: the world was left before the end");
        restore();
        write();
        finished = true;
    }

    private void begin() {
        saved = new Saved(mc.options.enableVsync().get(), mc.options.framerateLimit().get(), mc.options.inactivityFpsLimit().get(),
            mc.options.renderDistance().get(), mc.options.pauseOnLostFocus, Hud.get().active, List.copyOf(Modules.get().getActive()),
            mc.gameMode.getPlayerMode().getName(), mc.level.dimension().identifier().toString(), mc.player.getX(), mc.player.getY(), mc.player.getZ(),
            mc.player.getYRot(), mc.player.getXRot());
        started = true;

        mc.options.pauseOnLostFocus = false;
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260); // the top of the slider: unlimited
        mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
        command("gamemode spectator @a");
        command("execute in minecraft:overworld run tp @a " + SPOT_X + " " + SPOT_Y + " " + SPOT_Z + " 0 " + PITCH);
        command("weather clear 999999");

        log("Minecraft " + SharedConstants.getCurrentVersion().name() + ", Java " + System.getProperty("java.version")
            + ", window " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", mods: " + mods());
        log("each run: " + MEASURE_TICKS / 20 + " s, one turn; vertical sync and frame limit off");
        csv.add("scenario,render_distance,run,frames,average_fps,low_1_fps,low_01_fps,p99_ms,worst_ms");
        prepareScenario();
    }

    private void prepareScenario() {
        Scenario current = SCENARIOS.get(scenario);
        mc.options.renderDistance().set(current.renderDistance());
        mc.options.broadcastOptions();
        for (Module module : List.copyOf(Modules.get().getActive())) module.disable();
        if (current.heavy()) {
            for (Class<? extends Module> type : HEAVY) Modules.get().get(type).enable();
        }
        Hud.get().active = current.heavy();
        command("time set noon");
        runs.clear();
        ticks = 0;
    }

    private void endRun() {
        Scenario current = SCENARIOS.get(scenario);
        FrameTimes.Summary run = frames.summary();
        runs.add(run);
        csv.add(String.format(Locale.ROOT, "%s,%d,%d,%d,%.1f,%.1f,%.1f,%.2f,%.2f", current.name(), current.renderDistance(), runs.size(),
            run.frames(), run.averageFps(), run.low1Fps(), run.low01Fps(), run.p99Millis(), run.worstMillis()));
        log(current.name() + " at " + current.renderDistance() + " chunks, run " + runs.size() + ": " + line(run.averageFps(), run.low1Fps(), run.low01Fps(), run.p99Millis()));
        if (runs.size() < RUNS) {
            command("time set noon"); // every run in the same light
            return;
        }

        log("MEDIAN " + current.name() + " at " + current.renderDistance() + " chunks: " + line(median(FrameTimes.Summary::averageFps),
            median(FrameTimes.Summary::low1Fps), median(FrameTimes.Summary::low01Fps), median(FrameTimes.Summary::p99Millis)));
        if (++scenario < SCENARIOS.size()) prepareScenario();
        else finish();
    }

    private static String line(double average, double low1, double low01, double p99) {
        return String.format(Locale.ROOT, "average %.0f fps, 1%% low %.0f, 0.1%% low %.0f, 99th percentile frame %.2f ms", average, low1, low01, p99);
    }

    private double median(ToDoubleFunction<FrameTimes.Summary> value) {
        return runs.stream().sorted(Comparator.comparingDouble(value)).map(value::applyAsDouble).toList().get(runs.size() / 2);
    }

    private static String mods() {
        return String.join(" ", FabricLoader.getInstance().getAllMods().stream()
            .filter(mod -> mod.getContainingMod().isEmpty())
            .map(mod -> mod.getMetadata().getId() + "-" + mod.getMetadata().getVersion().getFriendlyString())
            .sorted()
            .toList());
    }

    private void finish() {
        restore();
        log("DONE");
        write();
        finished = true;
        if (exitWhenDone) mc.stop();
    }

    private void restore() {
        if (saved == null) return;

        for (Module module : List.copyOf(Modules.get().getActive())) {
            if (!saved.modules().contains(module)) module.disable();
        }
        for (Module module : saved.modules()) module.enable();
        Hud.get().active = saved.hud();

        mc.options.enableVsync().set(saved.vsync());
        mc.options.framerateLimit().set(saved.frameLimit());
        mc.options.inactivityFpsLimit().set(saved.inactivity());
        mc.options.renderDistance().set(saved.renderDistance());
        mc.options.pauseOnLostFocus = saved.pauseOnLostFocus();
        mc.options.broadcastOptions();
        mc.options.save();

        command("execute in " + saved.dimension() + " run tp @a " + saved.x() + " " + saved.y() + " " + saved.z() + " " + saved.yaw() + " " + saved.pitch());
        command("gamemode " + saved.gameMode() + " @a");
        saved = null;
    }

    /** Waits for the server: when the world is being left, a command merely queued might never run. */
    private void command(String command) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        server.executeBlocking(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
    }

    private void log(String line) {
        report.add(line);
        VexoraClient.LOG.info("[VEXORA-BENCH] {}", line);
    }

    private void write() {
        try {
            File folder = new File(VexoraClient.FOLDER, "bench");
            folder.mkdirs();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            Files.write(new File(folder, stamp + ".csv").toPath(), csv);
            Files.write(new File(folder, stamp + ".txt").toPath(), report);
            Files.write(new File(folder, "last.txt").toPath(), report);
        } catch (IOException e) {
            VexoraClient.LOG.error("[VEXORA-BENCH] could not write the results", e);
        }
    }
}
