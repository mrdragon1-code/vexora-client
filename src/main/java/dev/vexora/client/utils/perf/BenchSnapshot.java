/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.utils.perf;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.systems.hud.Hud;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.systems.modules.Modules;
import dev.vexora.client.utils.Utils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.server.MinecraftServer;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static dev.vexora.client.VexoraClient.mc;

/**
 * Everything the benchmark changes, as it was before. While measuring it is also kept on disk, so that a game that dies in
 * the middle gets its settings back at the next start, and its player back when that world is opened again.
 */
public final class BenchSnapshot {
    private static final File FILE = new File(VexoraClient.FOLDER, "bench-restore.properties");
    private static final List<String> SETTINGS = List.of("vsync", "frameLimit", "inactivity", "renderDistance", "pauseOnLostFocus", "hud", "modules");

    /** A snapshot left by an earlier game whose player is still to be put back. */
    private static BenchSnapshot leftOver;

    private final Properties values;

    private BenchSnapshot(Properties values) {
        this.values = values;
    }

    /** Takes down how things are now, in memory and on disk. */
    static BenchSnapshot capture() {
        if (leftOver != null) VexoraClient.EVENT_BUS.unsubscribe(leftOver);

        Properties values = new Properties();
        values.setProperty("vsync", String.valueOf(mc.options.enableVsync().get()));
        values.setProperty("frameLimit", String.valueOf(mc.options.framerateLimit().get()));
        values.setProperty("inactivity", mc.options.inactivityFpsLimit().get().name());
        values.setProperty("renderDistance", String.valueOf(mc.options.renderDistance().get()));
        values.setProperty("pauseOnLostFocus", String.valueOf(mc.options.pauseOnLostFocus));
        values.setProperty("hud", String.valueOf(Hud.get().active));
        values.setProperty("modules", String.join(",", Modules.get().getActive().stream().map(module -> module.name).toList()));
        values.setProperty("world", Utils.getWorldName());
        values.setProperty("gameMode", mc.gameMode.getPlayerMode().getName());
        values.setProperty("dimension", mc.level.dimension().identifier().toString());
        values.setProperty("position", mc.player.getX() + " " + mc.player.getY() + " " + mc.player.getZ() + " " + mc.player.getYRot() + " " + mc.player.getXRot());

        BenchSnapshot snapshot = new BenchSnapshot(values);
        snapshot.write();
        return snapshot;
    }

    /** Restores what a benchmark that never finished left behind: the settings now, the player when its world is open. */
    static void recover() {
        if (!FILE.exists()) return;

        try (Reader reader = Files.newBufferedReader(FILE.toPath())) {
            Properties values = new Properties();
            values.load(reader);
            leftOver = new BenchSnapshot(values);
            leftOver.restoreSettings();
            VexoraClient.EVENT_BUS.subscribe(leftOver);
            VexoraClient.LOG.info("[VEXORA-BENCH] a measurement was interrupted: settings put back");
        } catch (IOException | RuntimeException e) {
            VexoraClient.LOG.error("[VEXORA-BENCH] could not restore from {}", FILE, e);
            FILE.delete();
        }
    }

    /** Puts options, HUD and modules back and saves them; afterwards only the player is left on disk. */
    void restoreSettings() {
        if (!values.containsKey("vsync")) return;

        List<String> active = List.of(values.getProperty("modules").split(","));
        for (Module module : List.copyOf(Modules.get().getActive())) {
            if (!active.contains(module.name)) module.disable();
        }
        for (String name : active) {
            Module module = Modules.get().get(name);
            if (module != null) module.enable();
        }
        Hud.get().active = Boolean.parseBoolean(values.getProperty("hud"));

        mc.options.enableVsync().set(Boolean.parseBoolean(values.getProperty("vsync")));
        mc.options.framerateLimit().set(Integer.parseInt(values.getProperty("frameLimit")));
        mc.options.inactivityFpsLimit().set(InactivityFpsLimit.valueOf(values.getProperty("inactivity")));
        mc.options.renderDistance().set(Integer.parseInt(values.getProperty("renderDistance")));
        mc.options.pauseOnLostFocus = Boolean.parseBoolean(values.getProperty("pauseOnLostFocus"));
        mc.options.broadcastOptions();
        mc.options.save();
        Modules.get().save();
        Hud.get().save();

        SETTINGS.forEach(values::remove);
        write();
    }

    /** @return whether the player is back, which needs the world the snapshot was taken in, with its server running */
    boolean restorePlayer() {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || !Utils.getWorldName().equals(values.getProperty("world"))) return false;

        return runAndWait(server, "execute in " + values.getProperty("dimension") + " run tp @a " + values.getProperty("position"))
            && runAndWait(server, "gamemode " + values.getProperty("gameMode") + " @a");
    }

    static void delete() {
        FILE.delete();
    }

    /** Runs a command and waits for it, but not for ever: a server that is stopping may never get to it. */
    public static boolean runAndWait(MinecraftServer server, String command) {
        if (!server.isRunning()) return false;

        try {
            server.submit(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command)).get(5, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException e) {
            VexoraClient.LOG.warn("[VEXORA-BENCH] the server did not run '{}'", command, e);
            return false;
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || !restorePlayer()) return;

        delete();
        VexoraClient.EVENT_BUS.unsubscribe(this);
        VexoraClient.LOG.info("[VEXORA-BENCH] the player of the interrupted measurement is back");
    }

    private void write() {
        try (Writer writer = Files.newBufferedWriter(FILE.toPath())) {
            values.store(writer, "As it was before the benchmark; deleted once everything is back");
        } catch (IOException e) {
            VexoraClient.LOG.error("[VEXORA-BENCH] could not write {}", FILE, e);
        }
    }
}
