package com.futureold.worldgen;

import com.futureold.worldgen.world.level.ChunkPos;

/** Shim of 26.3's SharedConstants with all world generation debug switches off. */
public final class SharedConstants {

    /** 26.3's data version (its structure templates are saved in it). */
    public static final int WORLD_VERSION = 5023;

    public static final boolean DEBUG_ORE_VEINS = false;
    public static final boolean DEBUG_LARGE_DRIPSTONE = false;
    public static final boolean DEBUG_LARGE_SPELEOTHEM = false;
    public static final boolean DEBUG_CALCULATE_SOLID = false;
    public static final boolean DEBUG_FEATURE_COUNT = false;
    public static final boolean DEBUG_DISABLE_LIQUID_SPREADING = false;
    public static final boolean DEBUG_AQUIFERS = false;
    public static boolean debugGenerateSquareTerrainWithoutNoise = false;
    public static final boolean DEBUG_ONLY_GENERATE_HALF_THE_WORLD = false;
    public static final boolean DEBUG_DISABLE_FLUID_GENERATION = false;
    public static final boolean DEBUG_DISABLE_AQUIFERS = false;
    public static final boolean DEBUG_DISABLE_SURFACE = false;
    public static final boolean DEBUG_DISABLE_CARVERS = false;
    public static final boolean DEBUG_DISABLE_STRUCTURES = false;
    public static final boolean DEBUG_DISABLE_FEATURES = false;
    public static final boolean DEBUG_DISABLE_ORE_VEINS = false;
    public static final boolean DEBUG_DISABLE_BLENDING = false;
    public static final boolean DEBUG_DISABLE_BELOW_ZERO_RETROGENERATION = false;
    public static final boolean DEBUG_ENABLE_FARLANDS = false;
    public static final boolean IS_RUNNING_IN_IDE = false;
    public static final boolean DEBUG_STRUCTURE_EDIT_MODE = false;
    public static final boolean DEBUG_KEEP_JIGSAW_BLOCKS_DURING_STRUCTURE_GEN = false;

    private SharedConstants() {}

    public static boolean debugVoidTerrain(final ChunkPos pos) {
        return false;
    }
}
