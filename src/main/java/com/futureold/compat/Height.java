package com.futureold.compat;

import net.minecraft.world.World;

import cpw.mods.fml.common.Loader;
import io.github.extendedheight.api.ExtendedHeight;
import io.github.extendedheight.api.gen.CubicWorlds;

/**
 * The world's build limits, as 26.3's {@code level.getMinY()} / {@code getMaxY()}. The ExtendedHeight mod (modid
 * {@code extendedheight}, a soft dependency) can put a world's bottom below 0 and its top above 255; its API is
 * called here only, and only when the mod is loaded. A fixed extended world's top needs no API: the mod makes
 * {@link World#getHeight()} the world's {@code maxY + 1}.
 * <p>
 * A cubic ("infinite") world of ExtendedHeight is ±2^25 high, but shows other mods 0…255 ({@code getMinY}/{@code
 * getMaxY} and {@code getHeight()} are vanilla's there): its limits are taken here as the cubic ones, so the mod's AI
 * and blocks work at any y. Scans down to the bottom or up to the top (26.3's loops to {@code getMinY}) go no further
 * than {@link #SCAN} blocks from where they start in such a world ({@link #scanFloor}, {@link #scanCeiling}): its
 * {@code getBlock} loads an unloaded cube from disk, and there is no bottom near.
 */
public final class Height {

    public static final boolean LOADED = Loader.isModLoaded("extendedheight");

    /** ExtendedHeight's cubic world's limits by default (CubicLimits: |y| ≤ 2^25). */
    private static final int CUBIC_MIN_Y = -(1 << 25);
    private static final int CUBIC_MAX_Y = (1 << 25) - 1;
    /** How far a scan goes from its start in a cubic world. */
    public static final int SCAN = 64;

    private Height() {}

    private static java.lang.reflect.Method skyFogUp, skyFogDown;
    private static boolean skyFogLooked;

    /**
     * For F3: ExtendedHeight's sky fog shares above and below the horizon (its client SkyFog, by which it darkens the
     * fog's color looking down and tints it looking up), ", ExtendedHeight sky fog up U down D"; "" without it.
     */
    public static String skyFogDebug() {
        if (!skyFogLooked) {
            skyFogLooked = true;
            try {
                Class<?> c = Class.forName("io.github.extendedheight.client.SkyFog");
                skyFogUp = c.getMethod("up");
                skyFogDown = c.getMethod("down");
            } catch (ReflectiveOperationException | LinkageError e) {
                skyFogUp = skyFogDown = null;
            }
        }
        if (skyFogUp == null) {
            return "";
        }
        try {
            return String.format(
                java.util.Locale.ROOT,
                ", ExtendedHeight sky fog up %.2f down %.2f",
                (Float) skyFogUp.invoke(null),
                (Float) skyFogDown.invoke(null));
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }

    /** The world is ExtendedHeight's cubic one (both sides). */
    public static boolean isCubic(World world) {
        return LOADED && Api.isCubic(world);
    }

    /** The lowest y a block can be at: 0 in a vanilla world. */
    public static int minY(World world) {
        if (!LOADED) {
            return 0;
        }
        return Api.isCubic(world) ? CUBIC_MIN_Y : Api.minY(world);
    }

    /** The highest y a block can be at: 255 in a vanilla world. */
    public static int maxY(World world) {
        return isCubic(world) ? CUBIC_MAX_Y : world.getHeight() - 1;
    }

    /** 26.3's {@code isOutsideBuildHeight}. */
    public static boolean isOutside(World world, int y) {
        return y < minY(world) || y > maxY(world);
    }

    /** The lowest y a scan down from y goes to: the world's bottom, or {@link #SCAN} below in a cubic world. */
    public static int scanFloor(World world, int y) {
        int min = minY(world);
        return isCubic(world) ? Math.max(min, y - SCAN) : min;
    }

    /** The highest y a scan up from y goes to: the world's top, or {@link #SCAN} above in a cubic world. */
    public static int scanCeiling(World world, int y) {
        int max = maxY(world);
        return isCubic(world) ? Math.min(max, y + SCAN) : max;
    }

    /**
     * In a cubic world, one above its column's highest opaque block, without loading (ExtendedHeight's index), or
     * {@link Integer#MIN_VALUE} when unknown; elsewhere {@link Integer#MIN_VALUE} (a heightmap scan is cheap there).
     */
    public static int cubicSurfaceTop(World world, int x, int z) {
        return isCubic(world) ? Api.surfaceTop(world, x, z) : Integer.MIN_VALUE;
    }

    /**
     * How far above 26.3's y the world keeps its blocks: 64 in the overworld of a world "Default (26.3)" kept at 0…383
     * (WorldType26.STORED_MIN_Y), 0 elsewhere — and in such a world made at −64…319 before (ExtendedHeight keeps a
     * dimension's range in its level.dat). Other mods and vanilla see that world from 0, as a vanilla one (its bedrock
     * at 0); the player and the mod's 26.3 code see 26.3's heights, −64…319: what 26.3 means by y is {@link #to26}, a
     * y the player reads or types is 26.3's ({@link #from26}) — docs/world-compat.md, "Высота для других модов".
     */
    public static int shift(World world) {
        if (!LOADED || world == null || world.provider == null || world.provider.dimensionId != 0
            || !com.futureold.worldgen.platform.WorldTypes26.isFull(world)) {
            return 0;
        }
        return Api.minY(world) - com.futureold.worldgen.platform.WorldType26.MIN_Y;
    }

    /** 26.3's y of a block of the world ({@link #shift}): what the player sees, what 26.3's rules mean. */
    public static int to26(World world, int y) {
        return y - shift(world);
    }

    /** The world's y of 26.3's ({@link #shift}). */
    public static int from26(World world, int y) {
        return y + shift(world);
    }

    /** {@link #to26} of an entity's or a point's y. */
    public static double to26(World world, double y) {
        return y - shift(world);
    }

    /** {@link #from26} of a point's y. */
    public static double from26(World world, double y) {
        return y + shift(world);
    }

    /**
     * The overworld's {@link #shift} for code with no world (a 26.3 biome's temperature at a height): the overworld
     * loaded last, on either side (an integrated server's and its client's are the same world).
     */
    public static int overworldShift() {
        return overworldShift;
    }

    private static volatile int overworldShift;

    /** An overworld was loaded (WorldEvent.Load, both sides: Biomes3D.Events). */
    public static void overworldLoaded(World world) {
        if (world.provider != null && world.provider.dimensionId == 0) {
            overworldShift = shift(world);
        }
    }

    /** The biome at a point (ExtendedHeight's IBiomeAtProvider: a world "Default (26.3)"'s caves), else the column's. */
    public static net.minecraft.world.biome.BiomeGenBase biome(World world, int x, int y, int z) {
        return LOADED ? Api.biome(world, x, y, z) : com.futureold.worldgen.platform.Biomes3D.point(world, x, y, z);
    }

    /** The calls themselves; loaded only with the mod. */
    private static final class Api {

        static int minY(World world) {
            return ExtendedHeight.getMinY(world);
        }

        static boolean isCubic(World world) {
            return CubicWorlds.isCubic(world);
        }

        static net.minecraft.world.biome.BiomeGenBase biome(World world, int x, int y, int z) {
            return ExtendedHeight.getBiome(world, x, y, z);
        }

        static int surfaceTop(World world, int x, int z) {
            return CubicWorlds.surfaceTop(world, x, z);
        }
    }
}
