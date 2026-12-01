/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package meteordevelopment.meteorclient.systems.modules.render.seedxray;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/** {@link OreWorldView} over the chunks the client currently has. Not thread safe: one instance per worker thread. */
final class ClientOreView implements OreWorldView {
    private final ClientLevel level;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    private int cachedChunkX = Integer.MIN_VALUE;
    private int cachedChunkZ = Integer.MIN_VALUE;
    private @Nullable ChunkAccess cachedChunk;

    ClientOreView(ClientLevel level) {
        this.level = level;
    }

    @Nullable ChunkAccess chunk(int chunkX, int chunkZ) {
        if (chunkX != cachedChunkX || chunkZ != cachedChunkZ || cachedChunk == null) {
            cachedChunk = level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            cachedChunkX = chunkX;
            cachedChunkZ = chunkZ;
        }
        return cachedChunk;
    }

    @Override
    public int minY() {
        return level.getMinY();
    }

    @Override
    public int maxY() {
        return level.getMaxY();
    }

    @Override
    public @Nullable BlockState blockState(int x, int y, int z) {
        ChunkAccess chunk = chunk(x >> 4, z >> 4);
        return chunk == null ? null : chunk.getBlockState(cursor.set(x, y, z));
    }

    @Override
    public @Nullable Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
        ChunkAccess chunk = chunk(quartX >> 2, quartZ >> 2);
        return chunk == null ? null : chunk.getNoiseBiome(quartX, quartY, quartZ);
    }

    @Override
    public int oceanFloor(int x, int z) {
        ChunkAccess chunk = chunk(x >> 4, z >> 4);
        return chunk == null ? Integer.MIN_VALUE : chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
    }
}
