package com.futureold.worldgen.platform;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.chunk.IChunkProvider;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * The world type with 26.4's generator in 1.7.10's height, 0…255 ({@link LowWorld}): the type "Default" of new worlds,
 * with ExtendedHeight too ({@link WorldTypes26}); its biomes are as {@link WorldType26}'s.
 */
public class NormalType26 extends WorldType {

    public NormalType26() {
        super(WorldTypes26.LOW_NAME);
    }

    /** "Default" in its place; beside it (ModConfig.newDefaultWorld off) its own name. */
    @Override
    @SideOnly(Side.CLIENT)
    public String getTranslateName() {
        return WorldTypes26.replacesDefault() ? WorldType.DEFAULT.getTranslateName() : super.getTranslateName();
    }

    @Override
    public WorldChunkManager getChunkManager(World world) {
        return new WorldChunkManager26(world);
    }

    @Override
    public IChunkProvider getChunkGenerator(World world, String options) {
        return new ChunkProvider26(world, Terrain26.Dimension.OVERWORLD, true);
    }

    /** 26.4 has no particles of the void in its depths (the darkening over the last 32 blocks is 1.7.10's too). */
    @Override
    public boolean hasVoidParticles(boolean hasNoSky) {
        return false;
    }

    /** 26.4's overworld: attribute visual/cloud_height of dimension_type/overworld.json. */
    @Override
    public float getCloudHeight() {
        return 192.33F;
    }
}
