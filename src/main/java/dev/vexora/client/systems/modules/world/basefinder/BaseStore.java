/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.systems.modules.world.basefinder;

import com.google.gson.Gson;
import dev.vexora.client.VexoraClient;
import dev.vexora.client.systems.modules.world.basefinder.BaseScanner.ChunkHits;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * What Base Finder remembers about one dimension of one world or server: the relevant blocks of every chunk that has any,
 * the places the user does not want to hear about and the ones already announced.
 */
final class BaseStore {
    private static final Gson GSON = new Gson();

    final Long2ObjectOpenHashMap<ChunkHits> chunks = new Long2ObjectOpenHashMap<>();
    final LongArrayList ignored = new LongArrayList();
    final LongArrayList alerted = new LongArrayList();

    private record SavedChunk(long chunk, long[] blocks, byte[] kinds, boolean igloos, boolean deepDark, int ground) {
    }

    private record Saved(List<SavedChunk> chunks, long[] ignored, long[] alerted) {
    }

    /** @return what the file holds; empty when there is none, or when it cannot be read (it is then set aside) */
    static BaseStore load(Path file) {
        BaseStore store = new BaseStore();
        if (!Files.exists(file)) return store;

        try (Reader reader = Files.newBufferedReader(file)) {
            Saved saved = GSON.fromJson(reader, Saved.class);

            for (SavedChunk chunk : saved.chunks()) {
                ChunkHits hits = new ChunkHits();
                for (int i = 0; i < chunk.blocks().length; i++) hits.blocks.put(chunk.blocks()[i], chunk.kinds()[i]);
                hits.igloos = chunk.igloos();
                hits.deepDark = chunk.deepDark();
                hits.ground = chunk.ground();
                store.chunks.put(chunk.chunk(), hits);
            }
            store.ignored.addElements(0, saved.ignored());
            store.alerted.addElements(0, saved.alerted());
            return store;
        } catch (IOException | RuntimeException e) {
            Path aside = file.resolveSibling(file.getFileName() + ".bad");
            VexoraClient.LOG.error("[VEXORA-BASES] could not read {}, kept as {}", file, aside.getFileName(), e);
            try {
                Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveFailed) {
                VexoraClient.LOG.error("[VEXORA-BASES] could not set {} aside", file, moveFailed);
            }
            return new BaseStore();
        }
    }

    /** Writes everything next to the file first, so that a game that dies while writing leaves the old one whole. */
    void save(Path file) {
        List<SavedChunk> saved = new ArrayList<>(chunks.size());
        for (Long2ObjectMap.Entry<ChunkHits> entry : chunks.long2ObjectEntrySet()) {
            ChunkHits hits = entry.getValue();
            long[] blocks = new long[hits.blocks.size()];
            byte[] kinds = new byte[hits.blocks.size()];
            int i = 0;
            for (Long2ByteMap.Entry block : hits.blocks.long2ByteEntrySet()) {
                blocks[i] = block.getLongKey();
                kinds[i++] = block.getByteValue();
            }
            saved.add(new SavedChunk(entry.getLongKey(), blocks, kinds, hits.igloos, hits.deepDark, hits.ground));
        }

        try {
            Files.createDirectories(file.getParent());
            Path written = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(written)) {
                GSON.toJson(new Saved(saved, ignored.toLongArray(), alerted.toLongArray()), writer);
            }
            Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            VexoraClient.LOG.error("[VEXORA-BASES] could not write {}", file, e);
        }
    }
}
