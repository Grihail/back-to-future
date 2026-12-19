package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityBat;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ColorizerFoliage;
import net.minecraft.world.ColorizerGrass;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.futureold.FutureOld;
import com.futureold.ModConfig;
import com.futureold.worldgen.world.level.levelgen.LegacyRandomSource;
import com.futureold.worldgen.world.level.levelgen.WorldgenRandom;
import com.futureold.worldgen.world.level.levelgen.synth.NoiseStack;
import com.futureold.worldgen.world.level.levelgen.synth.SimplexNoise;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A biome of 26.3's overworld, Nether or End as a 1.7.10 biome (26.3's biome → 1.7.10's, as {@link LegacyStates} for blocks): a
 * point of a world "Default (26.3)" is one of these ({@link Biomes3D}), what the player sees and the mod reads; its
 * chunks' biome arrays and its chunk manager hold their {@link #vanilla} pairs instead, for vanilla and other mods
 * ({@link VanillaBiomes}, docs/world-compat.md). Registered in 1.7.10's biome array all the same (its ids keep
 * Biomes3D's quarts and the saved chunks). Read from 26.3's data (worldgen/biome/*.json and the overworld's dimension_type, both sides, no
 * registries): its climate — temperature with 26.3's height and FROZEN adjustment
 * (mixins/early/MixinBiomeGenBaseTemperature), downfall, precipitation — and its look, as 26.3's Biome and the
 * client's BiomeColors give them: grass (the colormap at the base temperature, or the biome's color, then its
 * modifier: dark forest, swamp), foliage and dry foliage, water and its fog (block/WaterLook), the sky (the biome's
 * sky_color for 1.7.10's sky, blended by Forge and ExtendedHeight) and the fog ({@code fog_color}: client/BiomeFog).
 * Mobs: 26.3's natural_mob_spawns of the mobs 1.7.10 has, for other mods (the natural spawning, entity/spawn, reads
 * 26.3's own lists of all the mobs). The Nether's and
 * the End's biomes (tags is_nether, is_end) are their dimensions' in the same world (ChunkProvider26 of the dimension),
 * their columns' biomes: 26.3's sources there read no depth.
 * <p>
 * Ids: config/futureold.cfg, section {@code biomes26}, by default from {@link #FIRST_ID} (free in vanilla and the
 * mods next to it: HBM 80…126); an id another biome has stops the game with what to change. Biomes of later versions
 * ({@link #ADDED}) take theirs after all the others, so that no default id moves.
 */
public final class LegacyBiome extends BiomeGenBase {

    public static final int FIRST_ID = 174;
    /** 26.3's sea level of the overworld (noise_settings overworld): the snow line is 17 above it. */
    private static final int SEA_LEVEL = 63;
    /** The sea level of the biome's dimension (its noise settings'): Biome.getHeightAdjustedTemperature's. */
    private final int seaLevel;
    /** 26.3's EnvironmentAttributes defaults and the overworld's dimension_type attributes. */
    public static int defaultSky = 0x78A7FF, defaultFog = 0xC0D8FF;
    private static final int DEFAULT_WATER_FOG = 0x050533;
    private static final float DEFAULT_WATER_FOG_END = 96.0F;

    /**
     * Biomes of versions after the first port (26.3), in the order they came: their default ids follow the End's, so
     * the others' stay (a config written before has only theirs).
     */
    private static final List<String> ADDED = Arrays.asList("ice_caves");

    private static final List<LegacyBiome> ALL = new ArrayList<>();
    private static final Map<String, LegacyBiome> BY_NAME = new HashMap<>();

    /** The dimension of 26.3 the biome is of (its tag is_overworld, is_nether or is_end). */
    public enum Dimension {
        OVERWORLD,
        NETHER,
        END
    }

    /** 26.3's name, without the namespace. */
    public final String name26;
    public final Dimension dimension;
    /**
     * The 1.7.10 biome other mods see in its place ({@link VanillaBiomes}): the chunks' biome arrays and the world's
     * chunk manager hold it.
     */
    public BiomeGenBase vanilla;
    private final float temperature26;
    private final float downfall26;
    private final boolean frozen;
    private final boolean precipitation;
    private final int grass;
    private final int foliage;
    /** The dry foliage's color or -1 for the colormap's. */
    public final int dryFoliage;
    private final String grassModifier;
    public final int water;
    public final int waterFog;
    public final float waterFogEnd;
    public final int sky;
    public final int fog;
    private final float spawningChance;
    /**
     * 26.3's visual/ambient_particles: the particle types (ash, white_ash, crimson_spore, warped_spore) and their
     * chances, in turn (client/AmbientParticles).
     */
    public final String[] ambientParticles;
    public final float[] ambientChances;

    private LegacyBiome(int id, String name, JsonObject json, Dimension dimension, int seaLevel, int dimensionSky,
        int dimensionFog) {
        super(id);
        this.name26 = name;
        this.dimension = dimension;
        this.seaLevel = seaLevel;
        setBiomeName(title(name));
        this.temperature26 = json.get("temperature")
            .getAsFloat();
        this.downfall26 = json.get("downfall")
            .getAsFloat();
        this.frozen = json.has("temperature_modifier") && "frozen".equals(
            json.get("temperature_modifier")
                .getAsString());
        this.precipitation = json.get("has_precipitation")
            .getAsBoolean();
        JsonObject effects = json.getAsJsonObject("effects");
        JsonObject attributes = json.has("attributes") ? json.getAsJsonObject("attributes") : new JsonObject();
        this.water = color(effects.get("water_color"), 0x3F76E4);
        this.grass = color(effects.get("grass_color"), -1);
        this.foliage = color(effects.get("foliage_color"), -1);
        this.dryFoliage = color(effects.get("dry_foliage_color"), -1);
        this.grassModifier = effects.has("grass_color_modifier") ? effects.get("grass_color_modifier")
            .getAsString() : "none";
        this.sky = color(attributes.get("minecraft:visual/sky_color"), dimensionSky);
        this.fog = color(attributes.get("minecraft:visual/fog_color"), dimensionFog);
        this.waterFog = color(attributes.get("minecraft:visual/water_fog_color"), DEFAULT_WATER_FOG);
        this.waterFogEnd = number(attributes.get("minecraft:visual/water_fog_end_distance"), DEFAULT_WATER_FOG_END);
        this.spawningChance = number(attributes.get("minecraft:gameplay/creature_world_gen_spawn_probability"), 0.1F);
        JsonElement particles = attributes.get("minecraft:visual/ambient_particles");
        if (particles != null && particles.isJsonObject() && particles.getAsJsonObject().has("argument")) {
            particles = particles.getAsJsonObject().get("argument");
        }
        JsonArray list = particles != null && particles.isJsonArray() ? particles.getAsJsonArray() : new JsonArray();
        this.ambientParticles = new String[list.size()];
        this.ambientChances = new float[list.size()];
        for (int i = 0; i < list.size(); i++) {
            JsonObject p = list.get(i).getAsJsonObject();
            this.ambientParticles[i] = strip(p.getAsJsonObject("particle").get("type").getAsString());
            this.ambientChances[i] = p.get("probability").getAsFloat();
        }
        // 1.7.10's climate: what its code (rain, snow, ice, the temperature categories) reads
        this.temperature = this.temperature26;
        this.rainfall = this.downfall26;
        this.enableRain = this.precipitation;
        this.enableSnow = this.precipitation && this.temperature26 < 0.15F;
        this.waterColorMultiplier = this.water;
        this.color = this.grass >= 0 ? this.grass : this.water;
        spawns(attributes.get("minecraft:gameplay/natural_mob_spawns"));
    }

    // ------------------------------------------------------------------ the biomes

    /**
     * Pre-init (both sides), with ExtendedHeight: every biome of 26.3's tag is_overworld, then of is_nether and is_end
     * (after them: the overworld's ids stay those they had before).
     */
    public static void register() {
        JsonElement dimension = DataPack.read("minecraft", "dimension_type/overworld.json");
        if (dimension != null) {
            JsonObject a = dimension.getAsJsonObject()
                .getAsJsonObject("attributes");
            defaultSky = color(a.get("minecraft:visual/sky_color"), defaultSky);
            defaultFog = color(a.get("minecraft:visual/fog_color"), defaultFog);
        }
        int next = FIRST_ID;
        next = register("is_overworld", Dimension.OVERWORLD, SEA_LEVEL, "overworld", next, false);
        next = register("is_nether", Dimension.NETHER, seaLevel("nether"), "the_nether", next, false);
        next = register("is_end", Dimension.END, seaLevel("end"), "the_end", next, false);
        next = register("is_overworld", Dimension.OVERWORLD, SEA_LEVEL, "overworld", next, true);
        next = register("is_nether", Dimension.NETHER, seaLevel("nether"), "the_nether", next, true);
        register("is_end", Dimension.END, seaLevel("end"), "the_end", next, true);
        ModConfig.saveIfChanged();
        VanillaBiomes.assign();
        FutureOld.LOGGER.info("26.3's biomes: {} (ids {})", ALL.size(), FIRST_ID + "…");
    }

    /** The sea level of 26.3's noise settings (nether 32, end 0). */
    private static int seaLevel(String settings) {
        return DataPack.read("minecraft", "worldgen/noise_settings/" + settings + ".json")
            .getAsJsonObject()
            .get("sea_level")
            .getAsInt();
    }

    /**
     * The biomes of a tag of 26.3, by name (or, {@code added}, those of {@link #ADDED} in its order), their ids from
     * {@code next} by default; the next id after them.
     */
    private static int register(String tag, Dimension dim, int seaLevel, String dimensionType, int next, boolean added) {
        // The sky and fog a biome does not set are its dimension's (EnvironmentAttributes: else black): the End's
        // sky is black, not the overworld's blue
        int dimensionSky = 0, dimensionFog = 0;
        JsonElement dimension = DataPack.read("minecraft", "dimension_type/" + dimensionType + ".json");
        if (dimension != null && dimension.getAsJsonObject().has("attributes")) {
            JsonObject a = dimension.getAsJsonObject().getAsJsonObject("attributes");
            dimensionSky = color(a.get("minecraft:visual/sky_color"), 0);
            dimensionFog = color(a.get("minecraft:visual/fog_color"), 0);
        }
        List<String> names = new ArrayList<>();
        for (JsonElement e : DataPack.read("minecraft", "tags/worldgen/biome/" + tag + ".json")
            .getAsJsonObject()
            .getAsJsonArray("values")) {
            if (e.isJsonPrimitive() && !BY_NAME.containsKey(strip(e.getAsString()))
                && ADDED.contains(strip(e.getAsString())) == added) {
                names.add(strip(e.getAsString()));
            }
        }
        if (added) {
            names.sort(Comparator.comparingInt(ADDED::indexOf));
        } else {
            Collections.sort(names);
        }
        for (String name : names) {
            int id = ModConfig.biomeId(name, next++);
            BiomeGenBase taken = id >= 0 && id < 256 ? BiomeGenBase.getBiomeGenArray()[id] : null;
            if (id < 0 || id > 255 || taken != null) {
                throw new IllegalStateException(
                    String.format(
                        Locale.ROOT,
                        "Biome id %d of 26.3's %s is %s: set another free one (0 to 255) as I:%s in config/futureold.cfg, section biomes26",
                        id,
                        name,
                        taken == null ? "out of range" : "taken by " + taken.biomeName + " (" + taken.getClass().getName() + ")",
                        name));
            }
            JsonElement json = DataPack.read("minecraft", "worldgen/biome/" + name + ".json");
            LegacyBiome b = new LegacyBiome(id, name, json.getAsJsonObject(), dim, seaLevel, dimensionSky, dimensionFog);
            ALL.add(b);
            BY_NAME.put(name, b);
            b.types();
        }
        return next;
    }

    public static List<LegacyBiome> all() {
        return Collections.unmodifiableList(ALL);
    }

    /** The biome of a 1.7.10 id, or null: what {@link Biomes3D} keeps. */
    public static LegacyBiome byId(int id) {
        BiomeGenBase b = BiomeGenBase.getBiomeGenArray()[id & 255];
        return b instanceof LegacyBiome l ? l : null;
    }

    /** The biome of a 26.3 name (with or without "minecraft:"), or null. */
    public static LegacyBiome of(String name26) {
        return BY_NAME.get(strip(name26));
    }

    private static String strip(String name) {
        return name.startsWith("minecraft:") ? name.substring(10) : name;
    }

    /** 26.3's English name from its id: cherry_grove is "Cherry Grove" (advancement/Biomes26 reads it back). */
    private static String title(String name) {
        StringBuilder s = new StringBuilder();
        for (String w : name.split("_")) {
            if (s.length() > 0) {
                s.append(' ');
            }
            s.append(Character.toUpperCase(w.charAt(0)))
                .append(w.substring(1));
        }
        return s.toString();
    }

    // ------------------------------------------------------------------ climate (26.3's Biome)

    /** 26.3's Biome.getHeightAdjustedTemperature at a block (its dimension's sea level): the FROZEN modifier, then the height. */
    public float temperatureAt(int x, int y, int z) {
        if (this.dimension == Dimension.OVERWORLD) {
            // the world's y: 26.3's in a world kept above it (com.futureold.compat.Height.shift; no world here)
            y -= com.futureold.compat.Height.overworldShift();
        }
        float t = this.frozen ? frozen(x, z, this.temperature26) : this.temperature26;
        int snowLevel = this.seaLevel + 17;
        if (y > snowLevel) {
            float v = Noises.TEMPERATURE.get(x / 8.0F, z / 8.0F) * 8.0F;
            return t - (v + y - snowLevel) * 0.05F / 40.0F;
        }
        return t;
    }

    /** 26.3's TemperatureModifier.FROZEN: patches of 0.2 (warm enough to rain) in the frozen oceans. */
    private static float frozen(int x, int z, float base) {
        double large = Noises.FROZEN.get(x * 0.05, z * 0.05) * 7.0F;
        double edge = Noises.BIOME_INFO.get(x * 0.2, z * 0.2);
        if (large + edge < 0.3 && Noises.BIOME_INFO.get(x * 0.09, z * 0.09) < 0.8) {
            return 0.2F;
        }
        return base;
    }

    /** 26.3's Biome's noises (its static fields: made here so that this class needs no worldgen registries). */
    private static final class Noises {

        static final SimplexNoise TEMPERATURE = new SimplexNoise(new WorldgenRandom(new LegacyRandomSource(1234L)), true);
        static final NoiseStack FROZEN;
        static final SimplexNoise BIOME_INFO = new SimplexNoise(new WorldgenRandom(new LegacyRandomSource(2345L)), true);

        static {
            WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(3456L));
            FROZEN = NoiseStack.builder()
                .add(new SimplexNoise(random, true), 1.0, 0.14285715F)
                .add(new SimplexNoise(random, true), 0.5, 0.2857143F)
                .add(new SimplexNoise(random, true), 0.25, 0.5714286F)
                .build();
        }
    }

    @Override
    public float getSpawningChance() {
        return this.spawningChance;
    }

    // ------------------------------------------------------------------ colors (26.3's Biome, BiomeColors)

    /** 26.3's Biome.getGrassColor: the color or the colormap at the base temperature, then the modifier. */
    @Override
    public int getBiomeGrassColor(int x, int y, int z) {
        int base = this.grass >= 0 ? this.grass
            : ColorizerGrass.getGrassColor(clamp(this.temperature26), clamp(this.downfall26));
        return getModdedBiomeGrassColor(modifyGrass(x, z, base) & 0xFFFFFF);
    }

    /** 26.3's BiomeSpecialEffects.GrassColorModifier. */
    private int modifyGrass(double x, double z, int base) {
        switch (this.grassModifier) {
            case "dark_forest":
                return (base & 0xFEFEFE) + 0x28340A >> 1;
            case "swamp":
                return Noises.BIOME_INFO.get(x * 0.0225, z * 0.0225) < -0.1 ? 0x4C763C : 0x6A7039;
            default:
                return base;
        }
    }

    @Override
    public int getBiomeFoliageColor(int x, int y, int z) {
        int c = this.foliage >= 0 ? this.foliage
            : ColorizerFoliage.getFoliageColor(clamp(this.temperature26), clamp(this.downfall26));
        return getModdedBiomeFoliageColor(c & 0xFFFFFF);
    }

    /** The dry foliage colormap's coordinates as 26.3 reads it: the base temperature and downfall, clamped. */
    public double dryTemperature() {
        return clamp(this.temperature26);
    }

    public double dryDownfall() {
        return clamp(this.downfall26);
    }

    /** 26.3's sky_color (Forge blends it over the biomes around, ExtendedHeight at the camera's height). */
    @Override
    public int getSkyColorByTemp(float temperature) {
        return this.sky;
    }

    private static double clamp(float v) {
        return MathHelper.clamp_float(v, 0.0F, 1.0F);
    }

    // ------------------------------------------------------------------ data

    private static int color(JsonElement e, int fallback) {
        if (e == null) {
            return fallback;
        }
        if (e.isJsonObject() && e.getAsJsonObject()
            .has("argument")) {
            return color(
                e.getAsJsonObject()
                    .get("argument"),
                fallback);
        }
        String s = e.getAsString();
        return Integer.parseInt(s.startsWith("#") ? s.substring(1) : s, 16) & 0xFFFFFF;
    }

    /** A number attribute: the value, or its multiply modifier on the default. */
    private static float number(JsonElement e, float fallback) {
        if (e == null) {
            return fallback;
        }
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            float v = o.get("argument")
                .getAsFloat();
            String m = o.has("modifier") ? o.get("modifier")
                .getAsString() : "override";
            switch (m) {
                case "multiply":
                    return fallback * v;
                case "add":
                    return fallback + v;
                default:
                    return v;
            }
        }
        return e.getAsFloat();
    }

    /** 26.3's mobs of each category that 1.7.10 has. */
    private static final Map<String, Class<? extends EntityLiving>> VANILLA_MOBS = new HashMap<>();

    static {
        VANILLA_MOBS.put("sheep", EntitySheep.class);
        VANILLA_MOBS.put("pig", EntityPig.class);
        VANILLA_MOBS.put("chicken", EntityChicken.class);
        VANILLA_MOBS.put("cow", EntityCow.class);
        VANILLA_MOBS.put("horse", EntityHorse.class);
        VANILLA_MOBS.put("wolf", EntityWolf.class);
        VANILLA_MOBS.put("ocelot", EntityOcelot.class);
        VANILLA_MOBS.put("mooshroom", EntityMooshroom.class);
        VANILLA_MOBS.put("spider", EntitySpider.class);
        VANILLA_MOBS.put("zombie", EntityZombie.class);
        VANILLA_MOBS.put("skeleton", EntitySkeleton.class);
        VANILLA_MOBS.put("creeper", EntityCreeper.class);
        VANILLA_MOBS.put("slime", EntitySlime.class);
        VANILLA_MOBS.put("enderman", EntityEnderman.class);
        VANILLA_MOBS.put("witch", EntityWitch.class);
        VANILLA_MOBS.put("bat", EntityBat.class);
        VANILLA_MOBS.put("squid", EntitySquid.class);
        // the Nether's
        VANILLA_MOBS.put("ghast", net.minecraft.entity.monster.EntityGhast.class);
        VANILLA_MOBS.put("zombified_piglin", net.minecraft.entity.monster.EntityPigZombie.class);
        VANILLA_MOBS.put("magma_cube", net.minecraft.entity.monster.EntityMagmaCube.class);
        VANILLA_MOBS.put("blaze", net.minecraft.entity.monster.EntityBlaze.class);
        // 1.7.10's wither skeleton is its skeleton, which the Nether makes one (entity/spawn/MobTypes26.finish)
        VANILLA_MOBS.put("wither_skeleton", EntitySkeleton.class);
    }

    private void spawns(JsonElement e) {
        this.spawnableMonsterList.clear();
        this.spawnableCreatureList.clear();
        this.spawnableWaterCreatureList.clear();
        this.spawnableCaveCreatureList.clear();
        if (e == null) {
            return;
        }
        JsonObject o = e.getAsJsonObject();
        if (o.has("argument")) {
            o = o.getAsJsonObject("argument");
        }
        JsonObject byCategory = o.getAsJsonObject("spawns_by_category");
        if (byCategory == null) {
            return;
        }
        add(byCategory, "monster", this.spawnableMonsterList);
        add(byCategory, "creature", this.spawnableCreatureList);
        add(byCategory, "water_creature", this.spawnableWaterCreatureList);
        add(byCategory, "ambient", this.spawnableCaveCreatureList);
    }

    /** The vanilla 1.7.10 mob of a 26.3 entity id (minecraft:zombie), or null: what a biome's or a structure's spawns name. */
    static Class<? extends EntityLiving> vanillaMob(String id) {
        return VANILLA_MOBS.get(strip(id));
    }

    private static void add(JsonObject byCategory, String category, List<SpawnListEntry> to) {
        JsonArray list = byCategory.getAsJsonArray(category);
        if (list == null) {
            return;
        }
        for (JsonElement e : list) {
            JsonObject s = e.getAsJsonObject();
            Class<? extends EntityLiving> mob = VANILLA_MOBS.get(
                strip(
                    s.get("type")
                        .getAsString()));
            if (mob == null) {
                continue;
            }
            int min, max;
            JsonElement count = s.get("count");
            if (count.isJsonObject()) {
                min = count.getAsJsonObject()
                    .get("min_inclusive")
                    .getAsInt();
                max = count.getAsJsonObject()
                    .get("max_inclusive")
                    .getAsInt();
            } else {
                min = max = count.getAsInt();
            }
            to.add(
                new SpawnListEntry(
                    mob,
                    s.get("weight")
                        .getAsInt(),
                    min,
                    max));
        }
    }

    // ------------------------------------------------------------------ Forge's types (other mods find the biomes)

    private void types() {
        List<BiomeDictionary.Type> t = new ArrayList<>();
        String n = this.name26;
        if (tagged("is_nether")) {
            t.add(BiomeDictionary.Type.NETHER);
            if (n.endsWith("_forest")) {
                t.add(BiomeDictionary.Type.FOREST);
            }
        }
        if (tagged("is_end")) {
            t.add(BiomeDictionary.Type.END);
        }
        if (tagged("is_ocean") || tagged("is_deep_ocean")) {
            t.add(BiomeDictionary.Type.OCEAN);
            t.add(BiomeDictionary.Type.WATER);
        }
        if (tagged("is_river")) {
            t.add(BiomeDictionary.Type.RIVER);
            t.add(BiomeDictionary.Type.WATER);
        }
        if (tagged("is_beach")) {
            t.add(BiomeDictionary.Type.BEACH);
        }
        if (tagged("is_forest")) {
            t.add(BiomeDictionary.Type.FOREST);
        }
        if (tagged("is_taiga")) {
            t.add(BiomeDictionary.Type.CONIFEROUS);
        }
        if (tagged("is_jungle")) {
            t.add(BiomeDictionary.Type.JUNGLE);
            t.add(BiomeDictionary.Type.DENSE);
            t.add(BiomeDictionary.Type.WET);
        }
        if (tagged("is_savanna")) {
            t.add(BiomeDictionary.Type.SAVANNA);
            t.add(BiomeDictionary.Type.SPARSE);
        }
        if (tagged("is_badlands")) {
            t.add(BiomeDictionary.Type.MESA);
            t.add(BiomeDictionary.Type.SANDY);
        }
        if (tagged("is_mountain")) {
            t.add(BiomeDictionary.Type.MOUNTAIN);
        }
        if (tagged("is_hill")) {
            t.add(BiomeDictionary.Type.HILLS);
        }
        if (n.contains("swamp")) {
            t.add(BiomeDictionary.Type.SWAMP);
            t.add(BiomeDictionary.Type.WET);
        }
        if (n.equals("desert")) {
            t.add(BiomeDictionary.Type.SANDY);
        }
        if (n.contains("plains") || n.equals("meadow")) {
            t.add(BiomeDictionary.Type.PLAINS);
        }
        if (n.equals("mushroom_fields")) {
            t.add(BiomeDictionary.Type.MUSHROOM);
        }
        if (n.equals("dark_forest") || n.equals("pale_garden")) {
            t.add(BiomeDictionary.Type.SPOOKY);
            t.add(BiomeDictionary.Type.DENSE);
        }
        if (n.equals("lush_caves") || n.equals("cherry_grove") || n.equals("flower_forest")) {
            t.add(BiomeDictionary.Type.LUSH);
        }
        if (this.enableSnow || this.frozen) {
            t.add(BiomeDictionary.Type.SNOWY);
        }
        if (this.temperature26 < 0.3F) {
            t.add(BiomeDictionary.Type.COLD);
        } else if (this.temperature26 >= 1.0F) {
            t.add(BiomeDictionary.Type.HOT);
        }
        if (!this.precipitation) {
            t.add(BiomeDictionary.Type.DRY);
        }
        if (t.isEmpty()) {
            t.add(BiomeDictionary.Type.PLAINS);
        }
        BiomeDictionary.registerBiomeType(this, t.toArray(new BiomeDictionary.Type[0]));
    }

    private static Map<String, java.util.Set<String>> tags;

    private boolean tagged(String tag) {
        if (tags == null) {
            tags = new HashMap<>();
        }
        return tags.computeIfAbsent(tag, k -> {
            java.util.Set<String> set = new java.util.HashSet<>();
            JsonElement e = DataPack.read("minecraft", "tags/worldgen/biome/" + k + ".json");
            if (e != null) {
                for (JsonElement v : e.getAsJsonObject()
                    .getAsJsonArray("values")) {
                    if (v.isJsonPrimitive()) {
                        set.add(strip(v.getAsString()));
                    }
                }
            }
            return set;
        })
            .contains(this.name26);
    }
}
