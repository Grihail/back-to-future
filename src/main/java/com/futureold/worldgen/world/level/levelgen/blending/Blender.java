package com.futureold.worldgen.world.level.levelgen.blending;

import com.futureold.worldgen.util.context.ContextKey;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensitySampler;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensityVolume;

/** Shim of 26.3's {@code Blender}: always empty, there are no pre-1.18 chunks. */
public final class Blender {

    public static final ContextKey<Blender> CONTEXT_KEY = ContextKey.vanilla("blender");
    public static final ContextKey<DensitySampler> ALPHA_KEY = ContextKey.vanilla("blender/alpha");
    public static final ContextKey<DensitySampler> OFFSET_KEY = ContextKey.vanilla("blender/offset");
    private static final Blender EMPTY = new Blender();

    private Blender() {}

    public static Blender empty() {
        return EMPTY;
    }

    public boolean isEmpty() {
        return true;
    }

    public float blendDensity(final int blockX, final int blockY, final int blockZ, final float noiseValue) {
        return noiseValue;
    }

    public OutputBuffer blendOffsetAndFactor(final DensityVolume volume) {
        throw new UnsupportedOperationException("No old chunks to blend");
    }

    public static final class OutputBuffer {

        public DensitySampler createAlphaSampler() {
            throw new UnsupportedOperationException();
        }

        public DensitySampler createOffsetSampler() {
            throw new UnsupportedOperationException();
        }
    }
}
