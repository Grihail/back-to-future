package com.futureold.advancement;

import java.util.Locale;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

/** The 26.3 name of the biome at a place, for vanilla, other mods' and the 26.3 world's biomes. */
public final class Biomes26 {

    private Biomes26() {}

    /** Of a column: a world "Default (26.3)"'s is 26.3's (its chunks' arrays hold vanilla pairs for other mods). */
    public static String name(World world, int x, int z) {
        return name(com.futureold.worldgen.platform.Biomes3D.column(world, x, z));
    }

    /** At a point: a world "Default (26.3)"'s caves are biomes of their own (worldgen/platform/Biomes3D). */
    public static String name(World world, int x, int y, int z) {
        return name(com.futureold.compat.Height.biome(world, x, y, z));
    }

    /** 26.3's name of a biome of 1.7.10 or another mod (without the namespace), or null. */
    public static String name(BiomeGenBase b) {
        if (b == null) {
            return null;
        }
        if (b instanceof com.futureold.worldgen.platform.LegacyBiome) {
            return ((com.futureold.worldgen.platform.LegacyBiome) b).name26;
        }
        if (b.getClass()
            .getName()
            .startsWith("net.minecraft.")) {
            Advancements.all();
            String n = Advancements.biomes.get(b.biomeID);
            if (n != null) {
                return n;
            }
        }
        return b.biomeName == null ? null
            : b.biomeName.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_|_$", "");
    }
}
