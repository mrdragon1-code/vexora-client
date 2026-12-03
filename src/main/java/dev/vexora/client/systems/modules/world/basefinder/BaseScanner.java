/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.systems.modules.world.basefinder;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

/**
 * Reads the blocks of a chunk that tell a base apart. Block states and not block entities: beds and bookshelves have none.
 */
public final class BaseScanner {
    /** Marker blocks of one kind kept per chunk: they only say that a generated structure is there. */
    private static final int MARKERS_PER_CHUNK = 4;

    /** What is looked for. Saved by position in this list, so new kinds go at the end. */
    public enum Kind {
        CHEST("chest", "chests"),
        BARREL("barrel", "barrels"),
        SHULKER("shulker box", "shulker boxes"),
        FURNACE("furnace", "furnaces"),
        BED("bed", "beds"),
        STRAW_BED("straw bed", "straw beds"),
        ENCHANTING("enchanting table", "enchanting tables"),
        BOOKSHELF("bookshelf", "bookshelves"),
        // Markers of structures the game generates
        BELL("bell", "bells"),
        SPAWNER("spawner", "spawners"),
        TRIAL("trial spawner or vault", "trial spawners and vaults"),
        REINFORCED_DEEPSLATE("reinforced deepslate", "reinforced deepslate");

        public final String one, many;

        Kind(String one, String many) {
            this.one = one;
            this.many = many;
        }

        public boolean isMarker() {
            return ordinal() >= BELL.ordinal();
        }
    }

    /** The relevant blocks of one chunk, and what was learnt about its surroundings. */
    static final class ChunkHits {
        static final int NO_GROUND = Integer.MIN_VALUE;

        /** Packed block position to {@link Kind} ordinal. */
        final Long2ByteOpenHashMap blocks = new Long2ByteOpenHashMap();
        boolean igloos, deepDark;
        /** Height of the terrain around, kept so that a place is still described when its chunks are gone. */
        int ground = NO_GROUND;

        void put(long pos, Kind kind) {
            blocks.put(pos, (byte) kind.ordinal());
        }

        boolean sameBlocks(ChunkHits other) {
            return blocks.equals(other.blocks);
        }

        void readBiome(Level level) {
            for (long packed : blocks.keySet()) {
                Holder<Biome> biome = level.getBiome(BlockPos.of(packed));
                igloos = biome.is(BiomeTags.HAS_IGLOO);
                deepDark = biome.is(Biomes.DEEP_DARK);
                return;
            }
        }
    }

    private BaseScanner() {
    }

    public static @Nullable Kind classify(BlockState state) {
        Block block = state.getBlock();

        if (block instanceof ChestBlock) return Kind.CHEST;
        if (block instanceof BarrelBlock) return Kind.BARREL;
        if (block instanceof ShulkerBoxBlock) return Kind.SHULKER;
        if (block instanceof AbstractFurnaceBlock) return Kind.FURNACE;
        if (block instanceof AbstractBedBlock) {
            // One bed, two blocks: only the head counts
            if (state.getValue(AbstractBedBlock.PART) != BedPart.HEAD) return null;
            return block instanceof StrawBedBlock ? Kind.STRAW_BED : Kind.BED;
        }
        if (block == Blocks.ENCHANTING_TABLE) return Kind.ENCHANTING;
        if (block == Blocks.BOOKSHELF || block == Blocks.CHISELED_BOOKSHELF) return Kind.BOOKSHELF;
        if (block == Blocks.BELL) return Kind.BELL;
        if (block == Blocks.SPAWNER) return Kind.SPAWNER;
        if (block == Blocks.TRIAL_SPAWNER || block == Blocks.VAULT) return Kind.TRIAL;
        if (block == Blocks.REINFORCED_DEEPSLATE) return Kind.REINFORCED_DEEPSLATE;
        return null;
    }

    static ChunkHits scan(LevelChunk chunk) {
        ChunkHits hits = new ChunkHits();
        int[] markers = new int[Kind.values().length];
        LevelChunkSection[] sections = chunk.getSections();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();

        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            // The palette says at once whether a section can hold anything of interest
            if (section.hasOnlyAir() || !section.maybeHas(state -> classify(state) != null)) continue;

            int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        Kind kind = classify(section.getBlockState(x, y, z));
                        if (kind == null || kind.isMarker() && markers[kind.ordinal()]++ >= MARKERS_PER_CHUNK) continue;

                        hits.put(BlockPos.asLong(minX + x, minY + y, minZ + z), kind);
                    }
                }
            }
        }

        hits.readBiome(chunk.getLevel());
        return hits;
    }
}
