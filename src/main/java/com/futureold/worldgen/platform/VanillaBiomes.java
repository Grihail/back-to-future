package com.futureold.worldgen.platform;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * The 1.7.10 biome other mods see in place of each biome of 26.3 (docs/world-compat.md): the chunks' biome arrays of a
 * world "Default (26.3)" and its {@link WorldChunkManager26} hold these, so that vanilla, Forge and other mods read a
 * vanilla biome — its id, class, fields (rootHeight, heightVariation, temperature, rainfall), BiomeDictionary types and
 * spawn lists — where 26.3 has its own. 26.3's biome stays the mod's ({@link Biomes3D}, {@link LegacyBiome}).
 * <p>
 * By 26.3's renames of 1.7.10's biomes (DataFixers: extreme_hills is windswept_hills); the variants 26.3 added to a
 * biome are that biome (a mangrove swamp is a swamp, the peaks are ice mountains, the pale garden a roofed forest), the
 * cave biomes, which a column shows only by chance, plains (ice caves ice plains). The temperature's category of a pair
 * is the same (snow, rain or dry). The Nether's biomes are Hell, the End's Sky: the vanilla managers of those
 * dimensions (WorldChunkManagerHell) answer them there.
 * <p>
 * In 1.7.10 a biome is also its land: plains are even and at 63…70, and mods place by that (heightVariation, a type
 * PLAINS, a fixed height). 26.3 shapes the land apart from its biomes, and its plains are on plateaus and slopes too; so
 * where the land is not the pair's, the pair is the biome of the same kind that has such a land in 1.7.10
 * ({@link #of}, {@link Terrain26#land}): plains on a slope are extreme hills. The mod's own code never sees it.
 */
public final class VanillaBiomes {

    private VanillaBiomes() {}

    /** 26.3's overworld biome → 1.7.10's id (129 and up: 1.7.10's mutated biomes). */
    private static final Map<String, Integer> OVERWORLD = new HashMap<>();

    static {
        // water
        put(0, "ocean", "cold_ocean", "lukewarm_ocean", "warm_ocean");
        put(24, "deep_ocean", "deep_cold_ocean", "deep_lukewarm_ocean", "deep_frozen_ocean");
        put(10, "frozen_ocean");
        put(7, "river");
        put(11, "frozen_river");
        put(16, "beach");
        put(26, "snowy_beach");
        put(25, "stony_shore");
        put(14, "mushroom_fields");
        // flat land
        put(1, "plains", "meadow");
        put(129, "sunflower_plains");
        put(12, "snowy_plains");
        put(140, "ice_spikes");
        put(2, "desert");
        put(6, "swamp", "mangrove_swamp");
        // forests
        put(4, "forest", "dappled_forest");
        put(18, "cherry_grove");
        put(132, "flower_forest");
        put(27, "birch_forest");
        put(155, "old_growth_birch_forest");
        put(29, "dark_forest", "pale_garden");
        put(5, "taiga");
        put(30, "snowy_taiga", "grove");
        put(32, "old_growth_pine_taiga");
        put(160, "old_growth_spruce_taiga");
        put(21, "jungle", "bamboo_jungle");
        put(23, "sparse_jungle");
        // dry
        put(35, "savanna");
        put(36, "savanna_plateau");
        put(163, "windswept_savanna");
        put(37, "badlands");
        put(38, "wooded_badlands");
        put(165, "eroded_badlands");
        // mountains
        put(3, "windswept_hills", "stony_peaks");
        put(34, "windswept_forest");
        put(131, "windswept_gravelly_hills");
        put(13, "snowy_slopes", "jagged_peaks", "frozen_peaks");
        // under the ground
        put(1, "dripstone_caves", "lush_caves", "sulfur_caves", "deep_dark");
        put(12, "ice_caves");
    }

    /** A flat pair on a plateau → the biome of its kind with a high rootHeight. */
    private static final Map<Integer, Integer> HIGH = new HashMap<>();
    /** A pair on a slope → the biome of its kind with a heightVariation over 0.3, where there is one. */
    private static final Map<Integer, Integer> STEEP = new HashMap<>();

    static {
        land(1, 20, 3); // plains: extreme hills edge, extreme hills
        land(129, 20, 3);
        land(12, 13, 13); // ice plains: ice mountains
        land(2, 17, 17); // desert: its hills
        land(6, 134, 134); // swampland: M
        land(4, 18, 34); // forest: its hills, extreme hills+ (with trees)
        land(18, 18, 34);
        land(132, 132, 34);
        land(27, 28, 156); // birch forest: its hills, those M
        land(155, 28, 156);
        land(29, 157, 157); // roofed forest: M
        land(5, 19, 133); // taiga: its hills, M
        land(30, 31, 158);
        land(32, 33, 133);
        land(160, 33, 133);
        land(21, 22, 149); // jungle: its hills, M
        land(23, 151, 151);
        land(35, 36, 163); // savanna: its plateau, M
        land(36, 36, 164);
        land(37, 39, 167); // mesa: its plateau, that M
        land(38, 38, 166);
        land(165, 39, 167);
    }

    private static void land(int id, int high, int steep) {
        HIGH.put(id, high);
        STEEP.put(id, steep);
    }

    /** A pair as the land has it: itself, or the biome of its kind with such a land (water and mountains are themselves). */
    static BiomeGenBase of(BiomeGenBase pair, Terrain26.Land land) {
        if (land == Terrain26.Land.FLAT) {
            return pair;
        }
        Integer id = (land == Terrain26.Land.HIGH ? HIGH : STEEP).get(pair.biomeID);
        BiomeGenBase b = id == null ? null : BiomeGenBase.getBiomeGenArray()[id];
        return b == null ? pair : b;
    }

    private static void put(int id, String... names) {
        for (String n : names) {
            OVERWORLD.put(n, id);
        }
    }

    /**
     * Each biome's vanilla pair (pre-init, after {@link LegacyBiome#register}); a biome of 26.3's overworld without one
     * stops the game: a new version's biome gets its pair here.
     */
    static void assign() {
        for (LegacyBiome b : LegacyBiome.all()) {
            BiomeGenBase vanilla;
            if (b.dimension == LegacyBiome.Dimension.NETHER) {
                vanilla = BiomeGenBase.hell;
            } else if (b.dimension == LegacyBiome.Dimension.END) {
                vanilla = BiomeGenBase.sky;
            } else {
                Integer id = OVERWORLD.get(b.name26);
                vanilla = id == null ? null : BiomeGenBase.getBiome(id);
                if (vanilla == null) {
                    throw new IllegalStateException(
                        "26.3's biome " + b.name26 + " has no 1.7.10 pair: add it to worldgen/platform/VanillaBiomes");
                }
            }
            b.vanilla = vanilla;
        }
    }
}
