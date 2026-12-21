package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.IRenderHandler;

import com.futureold.compat.Height;
import com.futureold.worldgen.platform.Biomes3D;

/** Lets a dimension's own weather renderer see 26.3's biome where rain and snow fall, on its thread only. */
public final class WeatherBiome {

    private WeatherBiome() {}

    /** The thread in a weather renderer, or null. */
    private static volatile Thread drawing;

    /** Looking up 26.3's biome: its fallbacks ask the world again. */
    private static boolean inside;

    public static void render(IRenderHandler renderer, float partialTicks, WorldClient world, Minecraft mc) {
        drawing = Thread.currentThread();
        try {
            renderer.render(partialTicks, world, mc);
        } finally {
            drawing = null;
        }
    }

    /** 26.3's biome where rain falls in the column, while a weather renderer draws; else null, the world's own. */
    public static BiomeGenBase at(World world, int x, int z) {
        if (drawing != Thread.currentThread() || inside || !world.isRemote || !Biomes3D.has26(world)) {
            return null;
        }
        inside = true;
        try {
            return Height.biome(world, x, world.getPrecipitationHeight(x, z), z);
        } finally {
            inside = false;
        }
    }
}
