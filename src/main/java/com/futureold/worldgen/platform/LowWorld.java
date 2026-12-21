package com.futureold.worldgen.platform;

import java.util.Optional;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.level.levelgen.VerticalAnchor;
import com.futureold.worldgen.world.level.levelgen.structure.Structure;
import com.futureold.worldgen.world.level.levelgen.structure.pools.DimensionPadding;

/** 26.4's overworld squeezed into 0…255: −59…32 laid into 5…32, bedrock into 0…5. */
public final class LowWorld {

    /** The noise settings: data/futureold/worldgen/noise_settings/low/overworld.json. */
    public static final String SETTINGS = "futureold:low/overworld";
    public static final int MIN_Y = 0, HEIGHT = 256;
    /** 26.4's overworld heights: the anchors (above_bottom, below_top) of features and carvers are by them. */
    private static final int MIN_Y_26 = -64, HEIGHT_26 = 384;
    /** Under this the layers lie closer; the top of the bedrock in 26.4 and here (low.py's POINTS). */
    private static final int SAME = 32, BEDROCK_26 = -59, BEDROCK = 5;

    /** 26.4's fluid picker fills caves with lava below -54. */
    static final int LAVA_LEVEL = y(-54);
    /** Lava aquifers at and below this height, scaled from 26.4's y -10. */
    static final int LAVA_AQUIFERS = 14;

    /** Structures under the ground end here: the sea's floor is mostly higher. */
    private static final int STRUCTURES_TOP = 50;

    private LowWorld() {}

    /** A height of 26.4's overworld in the low one (under the bottom stays under it). */
    public static int y(int y26) {
        if (y26 >= SAME) {
            return y26;
        }
        if (y26 <= BEDROCK_26) {
            return y26 - MIN_Y_26;
        }
        return BEDROCK + Math.round((y26 - BEDROCK_26) * (float) (SAME - BEDROCK) / (SAME - BEDROCK_26));
    }

    /** VerticalAnchor.Context of what is picked in 26.4's heights: its y() lays them here. */
    public static VerticalAnchor.Context anchors(int seaLevel) {
        return new VerticalAnchor.Context(MIN_Y_26, HEIGHT_26, seaLevel, true);
    }

    /** Start height of an underground jigsaw structure, squeezing only the space below it. */
    public static int structureStart(VerticalAnchor.Context anchors, int y26) {
        return anchors.low() ? y26 + 57 : y26;
    }

    /** Trial chambers (the structure with a padding) grow between the bedrock and the land, not through it. */
    public static DimensionPadding padding(VerticalAnchor.Context anchors, DimensionPadding padding) {
        return !anchors.low() || padding == DimensionPadding.ZERO ? padding
            : new DimensionPadding(BEDROCK, HEIGHT - STRUCTURES_TOP);
    }

    /** The structure's biome is looked for at the depth of its start in 26.4 (an ancient city's: the deep dark). */
    public static Optional<Structure.GenerationStub> biomeAtDepth(VerticalAnchor.Context anchors, int y26, Optional<Structure.GenerationStub> stub) {
        return !anchors.low() || stub.isEmpty() ? stub
            : Optional.of(new Structure.GenerationStub(new BlockPos(stub.get().position().getX(), y(y26), stub.get().position().getZ()),
                stub.get().generator()));
    }
}
