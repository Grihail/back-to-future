package com.futureold.worldgen.platform;

import net.minecraftforge.event.world.WorldEvent;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Direction;
import com.futureold.worldgen.util.Mth;
import com.futureold.worldgen.world.level.ChunkPos;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;
import com.futureold.worldgen.world.level.levelgen.Heightmap;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * A new world of 26.4 ({@link WorldTypes26}) gets its spawn as in 26.3 (MinecraftServer.setInitialSpawn), not by 1.7.10's search
 * for grass (up to 1000 tries at random places, each generating chunks: long, and with no grass yet it never finds): in
 * the chunks after FEATURES ({@link Decorations26}, the world's own), so a tree's leaves can be the spawn as in 26.3.
 * Where a player appears around it is {@link PlayerSpawn26}'s.
 */
public final class Spawn26 {

    static {
        // as 26.3's Bootstrap: the registries (with Fluids and Blocks) before anything naming a block
        com.futureold.worldgen.core.registries.BuiltInRegistries.bootstrap();
    }

    /** ChunkGenerator.getSpawnHeight (NoiseBasedChunkGenerator keeps it). */
    private static final int SPAWN_HEIGHT = 64;

    @SubscribeEvent
    public void onCreateSpawn(WorldEvent.CreateSpawnPosition event) {
        if (event.world.provider.dimensionId != 0 || !WorldTypes26.is26(event.world)) {
            return;
        }
        ChunkProvider26 provider = ChunkProvider26.of(event.world);
        Decorations26 decorations = provider != null ? provider.decorations()
            : new Decorations26(new Terrain26(event.world.getSeed(), Terrain26.Dimension.OVERWORLD, WorldTypes26.isLow(event.world)));
        BlockPos spawn = initialSpawn(decorations);
        // 26.3's y, the world's higher in a world kept above it (com.futureold.compat.Height.shift)
        event.world.getWorldInfo().setSpawnPosition(spawn.getX(), com.futureold.compat.Height.from26(event.world, spawn.getY()), spawn.getZ());
        event.setCanceled(true);
    }

    // MinecraftServer.setInitialSpawn (not a debug world; the bonus chest is 1.7.10's)
    public static BlockPos initialSpawn(final Decorations26 decorations) {
        ChunkPos spawnChunk = decorations.terrain().getOrigin();
        int height = SPAWN_HEIGHT;
        BlockPos spawn = spawnChunk.getWorldPosition().offset(8, height, 8);
        int xChunkOffset = 0;
        int zChunkOffset = 0;
        int dXChunk = 0;
        int dZChunk = -1;

        for (int i = 0; i < Mth.square(11); i++) {
            if (xChunkOffset >= -5 && xChunkOffset <= 5 && zChunkOffset >= -5 && zChunkOffset <= 5) {
                BlockPos testedPos = getSpawnPosInChunk(decorations, new ChunkPos(spawnChunk.x() + xChunkOffset, spawnChunk.z() + zChunkOffset));
                if (testedPos != null) {
                    spawn = testedPos;
                    break;
                }
            }

            if (xChunkOffset == zChunkOffset || xChunkOffset < 0 && xChunkOffset == -zChunkOffset || xChunkOffset > 0 && xChunkOffset == 1 - zChunkOffset) {
                int olddx = dXChunk;
                dXChunk = -dZChunk;
                dZChunk = olddx;
            }

            xChunkOffset += dXChunk;
            zChunkOffset += dZChunk;
        }
        return spawn;
    }

    // PlayerSpawnFinder.getSpawnPosInChunk
    private static BlockPos getSpawnPosInChunk(final Decorations26 decorations, final ChunkPos chunkPos) {
        WorldGenRegion26 level = decorations.levelAround(chunkPos.x(), chunkPos.z());
        for (int x = chunkPos.getMinBlockX(); x <= chunkPos.getMaxBlockX(); x++) {
            for (int z = chunkPos.getMinBlockZ(); z <= chunkPos.getMaxBlockZ(); z++) {
                BlockPos validSpawnPosition = getLevelRespawnPos(level, x, z);
                if (validSpawnPosition != null) {
                    return validSpawnPosition;
                }
            }
        }

        return null;
    }

    // PlayerSpawnFinder.getLevelRespawnPos (the overworld: no ceiling)
    private static BlockPos getLevelRespawnPos(final WorldGenRegion26 level, final int x, final int z) {
        ChunkAccess chunk = level.getChunk(x >> 4, z >> 4);
        int topY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
        if (topY < level.getMinY()) {
            return null;
        }

        int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        if (surface <= topY && surface > chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15)) {
            return null;
        }

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int y = topY + 1; y >= level.getMinY(); y--) {
            pos.set(x, y, z);
            BlockState blockState = level.getBlockState(pos);
            if (!blockState.getFluidState().isEmpty()) {
                break;
            }

            if (Block.isFaceFull(blockState.getCollisionShape(level, pos), Direction.UP)) {
                return pos.above().immutable();
            }
        }

        return null;
    }
}
