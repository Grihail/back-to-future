package com.futureold.worldgen.world.level.chunk;

import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.biome.BiomeGenerationSettings;

/** Generation shim of ChunkGenerator. */
public interface ChunkGenerator {

    int getMinY();

    int getGenDepth();

    int getSeaLevel();

    /** Not 26.4's: its overworld in a world of 0…255 (platform/LowWorld). */
    default boolean isLow() {
        return false;
    }

    /** 26.3's: the generation settings of a biome (its own; 26.3's generationSettingsGetter is Biome::getGenerationSettings). */
    default BiomeGenerationSettings getBiomeGenerationSettings(final Holder<Biome> biome) {
        return biome.value().getGenerationSettings();
    }

    /** Noise-only base column for structures that sit on the surface. */
    default com.futureold.worldgen.world.level.levelgen.NoiseColumn getBaseColumn(final int x, final int z,
        final com.futureold.worldgen.world.level.LevelHeightAccessor heightAccessor, final com.futureold.worldgen.world.level.levelgen.RandomState randomState) {
        throw new UnsupportedOperationException("futureold: NoiseBasedChunkGenerator.getBaseColumn is not ported yet");
    }

    // 26.4's ChunkGenerator.getFirstFreeHeight
    default int getFirstFreeHeight(final int x, final int z, final com.futureold.worldgen.world.level.levelgen.Heightmap.Types type,
        final com.futureold.worldgen.world.level.LevelHeightAccessor heightAccessor, final com.futureold.worldgen.world.level.levelgen.RandomState randomState) {
        com.futureold.worldgen.world.level.levelgen.NoiseColumn baseColumn = this.getBaseColumn(x, z, heightAccessor, randomState);

        return switch (type) {
            case WORLD_SURFACE, WORLD_SURFACE_WG -> baseColumn.topBlockY() + 1;
            default -> baseColumn.findTopSolidBlockY() + 1;
        };
    }

    default int getFirstOccupiedHeight(final int x, final int z, final com.futureold.worldgen.world.level.levelgen.Heightmap.Types type,
        final com.futureold.worldgen.world.level.LevelHeightAccessor heightAccessor, final com.futureold.worldgen.world.level.levelgen.RandomState randomState) {
        return this.getFirstFreeHeight(x, z, type, heightAccessor, randomState) - 1;
    }
}
