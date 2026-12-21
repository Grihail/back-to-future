package com.futureold.worldgen.platform;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.chunk.IChunkProvider;

import io.github.extendedheight.api.ExtendedHeight;
import io.github.extendedheight.api.IBiomeAtProvider;
import io.github.extendedheight.api.IVoidEffectsProvider;
import io.github.extendedheight.api.VoidEffects;

/** World type "Default (26.3)" with 26.3's generator and height -64..319; needs ExtendedHeight. */
public final class WorldType26 extends WorldType implements IVoidEffectsProvider, IBiomeAtProvider {

    /** 26.3's overworld: min_y and height of dimension_type/overworld.json. */
    public static final int MIN_Y = -64, MAX_Y = 319;
    /** Stored overworld range: from 0, 64 above 26.3's y, so it looks vanilla to other mods. */
    public static final int STORED_MIN_Y = 0, STORED_MAX_Y = MAX_Y - MIN_Y;

    private WorldType26() {
        super(WorldTypes26.FULL_NAME);
    }

    /** Pre-init, with ExtendedHeight loaded. */
    static WorldType register() {
        WorldType26 type = new WorldType26();
        ExtendedHeight.register(type, STORED_MIN_Y, STORED_MAX_Y);
        return type;
    }

    /** The type of 0…255 with ExtendedHeight: 26.4's biomes at a point by its IBiomeAtProvider too. */
    static WorldType low() {
        return new Low();
    }

    private static final class Low extends NormalType26 implements IBiomeAtProvider {

        @Override
        public BiomeGenBase getBiome(World world, int x, int y, int z, BiomeGenBase columnBiome) {
            return Biomes3D.at(world, x, y, z);
        }
    }

    /** The generator of the Nether or the End of a world of this type (ChunkProvider26.forDimension). */
    static IChunkProvider generator(World world, Terrain26.Dimension dimension) {
        return new ParallelChunkProvider26(world, dimension);
    }

    /** 26.3's land as 1.7.10's biomes, the same as the chunks' arrays (docs/world-compat.md). */
    @Override
    public WorldChunkManager getChunkManager(World world) {
        return new WorldChunkManager26(world);
    }

    @Override
    public IChunkProvider getChunkGenerator(World world, String options) {
        return generator(world, Terrain26.Dimension.OVERWORLD);
    }

    /** Sky darkens over the last 32 blocks above the bottom, and void particles only below it. */
    private static final VoidEffects VOID = VoidEffects.of(true, MIN_Y - 8, 0.5F),
        VOID_SHIFTED = VoidEffects.of(true, STORED_MIN_Y - 8, 0.5F);

    @Override
    public VoidEffects getVoidEffects(World world) {
        return com.futureold.compat.Height.shift(world) == 0 ? VOID : VOID_SHIFTED;
    }

    /** WorldProvider.getAverageGroundLevel: 1.7.10's sea level + 1 (64), at 26.3's height (Height.shift). */
    @Override
    public int getMinimumSpawnHeight(World world) {
        return super.getMinimumSpawnHeight(world) + com.futureold.compat.Height.shift(world);
    }

    /** The sky darkens below the sea (1.7.10's 63), at 26.3's height (Height.shift). */
    @Override
    public double getHorizon(World world) {
        return super.getHorizon(world) + com.futureold.compat.Height.shift(world);
    }

    /** 26.3's biome at a point: its quart's, as the chunk keeps them (null until known: the column's vanilla one). */
    @Override
    public BiomeGenBase getBiome(World world, int x, int y, int z, BiomeGenBase columnBiome) {
        return Biomes3D.at(world, x, y, z);
    }

    /** Cloud height of 26.3's overworld, in 26.3's y. */
    @Override
    public float getCloudHeight() {
        return 192.33F;
    }
}
