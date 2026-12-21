package com.futureold.worldgen.world.level;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.tags.FluidTags;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.blockscan.BlockMatcher;
import com.futureold.worldgen.world.level.blockscan.BoxBlockMatcher;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;
import com.futureold.worldgen.world.level.levelgen.Heightmap;
import com.futureold.worldgen.world.phys.AABB;

/** LevelReader shim: what generation reads of a level. */
public interface LevelReader extends CollisionGetter {

    /** 26.3's getChunk(x, z, status, loadOrGenerate) of a region: its column, or null outside it. */
    @Nullable ChunkAccess getChunk(int chunkX, int chunkZ);

    boolean hasChunk(int chunkX, int chunkZ);

    int getHeight(Heightmap.Types type, int x, int z);

    default boolean anyHeightMatches(
        final Heightmap.Types type, final int minX, final int minZ, final int maxX, final int maxZ, final int requiredMinY, final int requiredMaxY
    ) {
        for (int xprobe = minX; xprobe <= maxX; xprobe++) {
            for (int zprobe = minZ; zprobe <= maxZ; zprobe++) {
                int height = this.getHeight(type, xprobe, zprobe);
                if (height >= requiredMinY && height <= requiredMaxY) {
                    return true;
                }
            }
        }

        return false;
    }

    default int getHeight(final Heightmap.Types type, final BlockPos pos) {
        return this.getHeight(type, pos.getX(), pos.getZ());
    }

    Holder<Biome> getBiome(BlockPos pos);

    default boolean isClientSide() {
        return false;
    }

    int getSeaLevel();

    default BlockPos getHeightmapPos(final Heightmap.Types type, final BlockPos pos) {
        return new BlockPos(pos.getX(), this.getHeight(type, pos.getX(), pos.getZ()), pos.getZ());
    }

    default boolean isEmptyBlock(final BlockPos pos) {
        return this.getBlockState(pos).isAir();
    }

    default ChunkAccess getChunk(final BlockPos pos) {
        return this.getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }

    default boolean isWaterAt(final BlockPos pos) {
        return this.getFluidState(pos).is(FluidTags.WATER);
    }

    default boolean containsAnyLiquid(final AABB box) {
        return this.findBlocksIn(box).filterState(state -> !state.getFluidState().isEmpty()).anyMatched();
    }

    /** Light is made after the features (26.3's LIGHT status follows FEATURES): none yet. */
    default int getRawBrightness(final BlockPos pos, final int skyDarkening) {
        return 0;
    }

    /** 26.3's BlockAndLightGetter.getBrightness of a region before LIGHT: no block light yet, the sky's full. */
    default int getBrightness(final LightLayer layer, final BlockPos pos) {
        return layer == LightLayer.SKY ? 15 : 0;
    }

    default int getMaxLocalRawBrightness(final BlockPos pos) {
        return this.getRawBrightness(pos, 0);
    }

    default BlockMatcher findBlocksIn(final AABB box) {
        return this.findBlocksIn(BlockPos.containing(box.getMinPosition()), BlockPos.containing(box.getMaxPosition()));
    }

    default BlockMatcher findBlocksIn(final BlockPos from, final BlockPos to) {
        return new BoxBlockMatcher(this, from, to);
    }

    default boolean hasChunkAt(final BlockPos pos) {
        return this.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
    }
}
