package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.IRenderHandler;

import com.futureold.compat.Height;
import com.futureold.worldgen.platform.Biomes3D;

/**
 * Rain and snow that a dimension's own weather renderer draws (Forge's WorldProvider.getWeatherRenderer, in place of
 * EntityRenderer.renderRainSnow; any mod's: HBM's draws every one of its dimensions', the overworld too) see 26.3's
 * biome where they fall, as renderRainSnow does (pointbiome/MixinRainBiomeAt, ExtendedHeight's): while it draws, the
 * client world's getBiomeGenForCoords of a world "Default (26.3)" is 26.3's biome at the precipitation height, not
 * the vanilla pair (a meadow is Extreme Hills Edge's, which snows), so the flakes agree with the splashes and the
 * sound. Only the thread that draws (MixinEntityRendererWeatherBiome, MixinWorldWeatherBiome).
 */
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
