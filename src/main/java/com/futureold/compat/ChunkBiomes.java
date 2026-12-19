package com.futureold.compat;

import java.lang.reflect.Method;

import net.minecraft.world.chunk.Chunk;

/**
 * A chunk's column biome ids (index z << 4 | x). EndlessIDs keeps them in its own short array, and
 * {@code Chunk.getBiomeArray} then throws ("A mod that is incompatible with EndlessIDs has tried to access the biome
 * array"): with it, its {@code ChunkBiomeHook} array, which is the chunk's live one.
 */
public final class ChunkBiomes {

    private static final Method SHORTS = shorts();

    private ChunkBiomes() {}

    private static Method shorts() {
        try {
            return Class.forName("com.falsepattern.endlessids.mixin.helpers.ChunkBiomeHook")
                .getMethod("getBiomeShortArray");
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private static short[] endless(Chunk chunk) {
        if (SHORTS == null || !SHORTS.getDeclaringClass()
            .isInstance(chunk)) {
            return null;
        }
        try {
            return (short[]) SHORTS.invoke(chunk);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("EndlessIDs' biome array", e);
        }
    }

    /** The biome ids of the chunk's 256 columns, a copy. */
    public static int[] ids(Chunk chunk) {
        int[] out = new int[256];
        short[] s = endless(chunk);
        if (s != null) {
            for (int i = 0; i < 256; i++) {
                out[i] = s[i] & 0xFFFF;
            }
        } else {
            byte[] b = chunk.getBiomeArray();
            for (int i = 0; i < 256; i++) {
                out[i] = b[i] & 255;
            }
        }
        return out;
    }

    /** The biome id of one column. */
    public static int id(Chunk chunk, int x, int z) {
        short[] s = endless(chunk);
        return s != null ? s[(z & 15) << 4 | x & 15] & 0xFFFF : chunk.getBiomeArray()[(z & 15) << 4 | x & 15] & 255;
    }

    /** Sets the biome ids of the chunk's 256 columns. */
    public static void set(Chunk chunk, int[] ids) {
        short[] s = endless(chunk);
        if (s != null) {
            for (int i = 0; i < 256; i++) {
                s[i] = (short) ids[i];
            }
        } else {
            byte[] b = chunk.getBiomeArray();
            for (int i = 0; i < 256; i++) {
                b[i] = (byte) ids[i];
            }
        }
    }
}
