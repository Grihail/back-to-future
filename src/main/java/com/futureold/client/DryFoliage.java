package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;

import com.futureold.FutureOld;

/** Dry foliage color from its colormap, blended between biomes. */
public final class DryFoliage {

    /** 26.3's DryFoliageColor default, until the colormap is read. */
    private static final int DEFAULT = 0xA0732C;
    private static int[] map;
    private static boolean read;

    private DryFoliage() {}

    private static synchronized int[] map() {
        if (!read) {
            read = true;
            try {
                map = TextureUtil.readImageData(
                    Minecraft.getMinecraft()
                        .getResourceManager(),
                    new ResourceLocation(FutureOld.MOD_ID, "textures/colormap/dry_foliage.png"));
            } catch (Exception e) {
                FutureOld.LOGGER.error("No dry foliage colormap", e);
            }
        }
        return map;
    }

    private static int of(BiomeGenBase biome, int x, int y, int z) {
        int[] m = map();
        if (m == null || m.length < 65536) {
            return DEFAULT;
        }
        double t, r;
        if (biome instanceof com.futureold.worldgen.platform.LegacyBiome) {
            // 26.3's own: its color, or the colormap at its base temperature (Biome.getDryFoliageColor)
            com.futureold.worldgen.platform.LegacyBiome b = (com.futureold.worldgen.platform.LegacyBiome) biome;
            if (b.dryFoliage >= 0) {
                return b.dryFoliage;
            }
            t = b.dryTemperature();
            r = b.dryDownfall() * t;
        } else {
            t = MathHelper.clamp_float(biome.getFloatTemperature(x, y, z), 0.0F, 1.0F);
            r = MathHelper.clamp_float(biome.getFloatRainfall(), 0.0F, 1.0F) * t;
        }
        int i = (int) ((1.0D - t) * 255.0D);
        int j = (int) ((1.0D - r) * 255.0D);
        return m[j << 8 | i] & 0xFFFFFF;
    }

    public static int color(IBlockAccess world, int x, int y, int z) {
        int r = 0;
        int g = 0;
        int b = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int c = of(com.futureold.worldgen.platform.Biomes3D.point(world, x + dx, y, z + dz), x + dx, y, z + dz);
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
        }
        return (r / 9 & 255) << 16 | (g / 9 & 255) << 8 | b / 9 & 255;
    }

}
