package com.futureold.entity.spawn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.world.World;

import com.futureold.advancement.Biomes26;
import com.futureold.worldgen.platform.DataPack;
import com.futureold.worldgen.world.entity.MobCategory;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** A biome's natural mob spawns by its 26.3 name, or null for biomes 26.3 lacks. */
public final class BiomeSpawns26 {

    private BiomeSpawns26() {}

    /** A spawn entry: a 26.3 mob id or another mod's mob class. */
    public static final class Entry {

        /** 26.3's id without the namespace, or null for another mod's mob. */
        public final String id;
        public final Class<? extends EntityLiving> foreign;
        public final EnumCreatureType foreignType;
        public final int weight, min, max;

        Entry(String id, Class<? extends EntityLiving> foreign, EnumCreatureType foreignType, int weight, int min, int max) {
            this.id = id;
            this.foreign = foreign;
            this.foreignType = foreignType;
            this.weight = weight;
            this.min = min;
            this.max = max;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Entry)) {
                return false;
            }
            Entry e = (Entry) o;
            return java.util.Objects.equals(this.id, e.id) && this.foreign == e.foreign && this.min == e.min && this.max == e.max;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(this.id, this.foreign, this.min, this.max);
        }

        @Override
        public String toString() {
            return (this.id != null ? this.id : this.foreign.getSimpleName()) + "*" + this.weight + " " + this.min + "-" + this.max;
        }
    }

    /** MobSpawnCost. */
    public static final class Cost {

        public final double charge, energyBudget;

        Cost(double charge, double energyBudget) {
            this.charge = charge;
            this.energyBudget = energyBudget;
        }
    }

    public static final class Settings {

        public final String biome;
        final Map<MobCategory, List<Entry>> spawns = new EnumMap<>(MobCategory.class);
        final Map<String, Cost> costs = new HashMap<>();
        public final float creatureProbability;

        Settings(String biome, float creatureProbability) {
            this.biome = biome;
            this.creatureProbability = creatureProbability;
        }

        /** getMobsToSpawn. */
        public List<Entry> mobs(MobCategory category) {
            return this.spawns.getOrDefault(category, Collections.emptyList());
        }

        /** getMobSpawnCost of a 26.3 id, or null. */
        public Cost cost(String id) {
            return id == null ? null : this.costs.get(id);
        }
    }

    private static final Map<String, Settings> SETTINGS = new ConcurrentHashMap<>();
    private static final Settings NONE = new Settings("", 0.1F);

    /** The settings of a 26.3 biome name (without the namespace), or null where 26.3 has no such biome. */
    public static Settings of(String biome) {
        if (biome == null) {
            return null;
        }
        Settings s = SETTINGS.computeIfAbsent(biome, BiomeSpawns26::read);
        return s == NONE ? null : s;
    }

    /** The settings of the biome at a point (a cave biome of a world "Default (26.3)" too), or null. */
    public static Settings at(World world, int x, int y, int z) {
        return of(Biomes26.name(world, x, y, z));
    }

    private static Settings read(String biome) {
        JsonElement e = DataPack.read("minecraft", "worldgen/biome/" + biome + ".json");
        if (e == null || !e.isJsonObject()) {
            return NONE;
        }
        JsonObject attributes = e.getAsJsonObject()
            .has("attributes")
                ? e.getAsJsonObject()
                    .getAsJsonObject("attributes")
                : new JsonObject();
        Settings s = new Settings(biome, number(attributes.get("minecraft:gameplay/creature_world_gen_spawn_probability"), 0.1F));
        JsonElement spawns = attributes.get("minecraft:gameplay/natural_mob_spawns");
        if (spawns == null || !spawns.isJsonObject()) {
            return s;
        }
        JsonObject o = spawns.getAsJsonObject();
        if (o.has("argument")) {
            o = o.getAsJsonObject("argument");
        }
        JsonObject byCategory = o.has("spawns_by_category") ? o.getAsJsonObject("spawns_by_category") : new JsonObject();
        for (MobCategory category : MobCategory.values()) {
            JsonArray list = byCategory.has(category.getName()) ? byCategory.getAsJsonArray(category.getName()) : null;
            if (list != null) {
                s.spawns.put(category, entries(list));
            }
        }
        if (o.has("spawn_costs")) {
            for (Map.Entry<String, JsonElement> c : o.getAsJsonObject("spawn_costs")
                .entrySet()) {
                JsonObject cost = c.getValue()
                    .getAsJsonObject();
                s.costs.put(
                    MobTypes26.strip(c.getKey()),
                    new Cost(
                        cost.get("charge")
                            .getAsDouble(),
                        cost.get("energy_budget")
                            .getAsDouble()));
            }
        }
        return s;
    }

    /** A list of 26.3's spawner data (a biome's or a structure's): {type, weight, count: n or {min_inclusive, max_inclusive}}. */
    static List<Entry> entries(JsonArray list) {
        List<Entry> out = new ArrayList<>();
        for (JsonElement v : list) {
            JsonObject s = v.getAsJsonObject();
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
            out.add(
                new Entry(
                    MobTypes26.strip(
                        s.get("type")
                            .getAsString()),
                    null,
                    null,
                    s.get("weight")
                        .getAsInt(),
                    min,
                    max));
        }
        return Collections.unmodifiableList(out);
    }

    /** A structure's spawn override (its spawner data, by the 26.3 types' ids), made once. */
    static List<Entry> override(com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride override) {
        return OVERRIDES.computeIfAbsent(override, o -> {
            List<Entry> out = new ArrayList<>();
            for (com.futureold.worldgen.util.random.Weighted<com.futureold.worldgen.world.level.biome.MobSpawnSettings.SpawnerData> w : o
                .spawns()
                .unwrap()) {
                out.add(
                    new Entry(
                        MobTypes26.strip(
                            w.value()
                                .type()
                                .id()),
                        null,
                        null,
                        w.weight(),
                        w.value()
                            .count()
                            .minInclusive(),
                        w.value()
                            .count()
                            .maxInclusive()));
            }
            return Collections.unmodifiableList(out);
        });
    }

    private static final Map<com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride, List<Entry>> OVERRIDES = new ConcurrentHashMap<>();

    /** A structure's override by its data file (worldgen/structure/<name>.json, the category's), or null. */
    static List<Entry> structureOverride(String structure, MobCategory category) {
        return STRUCTURE_FILES.computeIfAbsent(structure + "/" + category.getName(), k -> {
            JsonElement e = DataPack.read("minecraft", "worldgen/structure/" + structure + ".json");
            if (e == null || !e.getAsJsonObject()
                .has("spawn_overrides")) {
                return Collections.emptyList();
            }
            JsonObject o = e.getAsJsonObject()
                .getAsJsonObject("spawn_overrides");
            return o.has(category.getName()) ? entries(
                o.getAsJsonObject(category.getName())
                    .getAsJsonArray("spawns"))
                : Collections.emptyList();
        });
    }

    private static final Map<String, List<Entry>> STRUCTURE_FILES = new ConcurrentHashMap<>();

    /** Another mod's mob of 1.7.10's spawn list. */
    static Entry foreign(net.minecraft.world.biome.BiomeGenBase.SpawnListEntry e, EnumCreatureType type) {
        return new Entry(null, e.entityClass, type, e.itemWeight, e.minGroupCount, e.maxGroupCount);
    }

    private static float number(JsonElement e, float otherwise) {
        if (e == null) {
            return otherwise;
        }
        if (e.isJsonObject() && e.getAsJsonObject()
            .has("argument")) {
            e = e.getAsJsonObject()
                .get("argument");
        }
        return e.isJsonPrimitive() ? e.getAsFloat() : otherwise;
    }

    // ------------------------------------------------------------------ biome tags

    private static final Map<String, Set<String>> TAGS = new ConcurrentHashMap<>();

    /** A 26.3 biome tag's biomes (names without the namespace; tags in it expanded). */
    public static Set<String> tag(String tag) {
        return TAGS.computeIfAbsent(tag, t -> {
            Set<String> out = new HashSet<>();
            read(t, out, new HashSet<>());
            return out;
        });
    }

    private static void read(String tag, Set<String> out, Set<String> seen) {
        if (!seen.add(tag)) {
            return;
        }
        JsonElement e = DataPack.read("minecraft", "tags/worldgen/biome/" + tag + ".json");
        if (e == null) {
            return;
        }
        for (JsonElement v : e.getAsJsonObject()
            .getAsJsonArray("values")) {
            String entry = v.isJsonObject() ? v.getAsJsonObject()
                .get("id")
                .getAsString() : v.getAsString();
            if (entry.startsWith("#")) {
                read(MobTypes26.strip(entry.substring(1)), out, seen);
            } else {
                out.add(MobTypes26.strip(entry));
            }
        }
    }

    /** The biome at the point is in the 26.3 tag. */
    public static boolean biomeTag(World world, int x, int y, int z, String tag) {
        String name = Biomes26.name(world, x, y, z);
        return name != null && tag(tag).contains(name);
    }
}
