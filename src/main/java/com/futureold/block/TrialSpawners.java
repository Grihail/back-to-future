package com.futureold.block;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.MobSpawnerBaseLogic;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.item.ArmorTrims;
import com.futureold.item.ItemModSpawnEgg;
import com.futureold.item.ModPotions;
import com.futureold.trade.Enchantments26;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Trial spawner and vault data: configs, loot tables, spawn entities and spawn egg use on spawners. */
public final class TrialSpawners {

    public static final String CONSUMABLES = "minecraft:spawners/trial_chamber/consumables";
    public static final String KEY = "minecraft:spawners/trial_chamber/key";
    public static final String ITEMS_TO_DROP_WHEN_OMINOUS = "minecraft:spawners/trial_chamber/items_to_drop_when_ominous";

    private static final class Data {

        Map<String, JsonObject> configs = Collections.emptyMap();
        Map<String, List<Pool>> loot = Collections.emptyMap();
        /** Vanilla 1.7.10's entity names by 26.3's ids. */
        Map<String, String> entities = Collections.emptyMap();
    }

    private static final class Pool {

        int rolls = 1;
        /** A uniform number of rolls: rolls to this. */
        Integer rollsMax;
        Float chance;
        List<Entry> entries;
    }

    private static final class Entry {

        int weight = 1;
        String item;
        int min = 1;
        int max = 1;
        String container;
        String potion;
        Map<String, Integer> enchantments;
        String[] trim;
        /** set_ominous_bottle_amplifier: uniform from, to (the bottle's damage). */
        int[] amplifier;
        /** set_instrument: one of these goat horn instruments (the horn's damage, item/ItemGoatHorn). */
        int[] instrument;
        /** enchant_with_levels: uniform levels from, to, of these enchantments. */
        int[] levels;
        List<String> options;
        /** enchant_randomly: one of these. */
        List<String> randomEnchantment;
        /** set_damage: uniform durability left from, to. */
        float[] damage;
        /** exploration_map: a map to the nearest structure, made where the loot is ({@link #explore}). */
        Explore explore;
        /** filtered by map_id: a map that found no structure is discarded. */
        boolean requireMap;
        /** set_stew_effect: one of these on a suspicious stew. */
        List<Stew> stew;
        /** set_name of the item's name (item_name): its translation key (item/ItemExplorerMap shows it). */
        String itemName;
        /** The entry's location_check: the biomes where the loot is (or not, inverted): {@link #where}, else {@link #explore}. */
        Biomes biomes;
        String table;
        List<Pool> pools;
    }

    /** A location_check of biomes (26.3's names), or its inverse. */
    private static final class Biomes {

        List<String> ids;
        boolean inverted;
    }

    /** SetStewEffectFunction's effect: 26.3's id, its duration uniform from, to (seconds, ticks if instantaneous). */
    private static final class Stew {

        String id;
        int min;
        int max;
        boolean instant;
    }

    /** ExplorationMapFunction's parameters (item/ExplorerMaps.explore). */
    private static final class Explore {

        List<String> destination;
        String decoration;
        int zoom = 2;
        int searchRadius = 50;
        boolean skipExistingChunks = true;
    }

    /** A rolled map's exploration, to make where the loot is (its stack's tag): {@link #explore}. */
    private static final String EXPLORE = "futureold:explore";
    /** A rolled stack's location_check, to test where the loot is (its stack's tag): {@link #explore}. */
    private static final String WHERE = "futureold:where";

    /** Vanilla's spawner's renderer (its cage with inner faces, client/BlockRenderers.Cage); 0 (vanilla's) on a server. */
    public static int spawnerRenderType;

    private static Data data;
    private static final Map<String, Config> NAMED = new HashMap<>();

    private TrialSpawners() {}

    /** Reads the tables at start-up, not at the first vault, spawner or chest that rolls one (a tick's spike). */
    public static void preload() {
        data();
    }

    private static Data data() {
        if (data == null) {
            try (InputStream in = TrialSpawners.class.getResourceAsStream("/assets/futureold/trial_spawners.json")) {
                // the generator's keys (rolls_max, random_enchantment, search_radius)
                data = new com.google.gson.GsonBuilder()
                    .setFieldNamingPolicy(com.google.gson.FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
                    .create()
                    .fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("trial_spawners.json", e);
                data = new Data();
            }
        }
        return data;
    }

    // ------------------------------------------------------------------ configs

    /** A weighted thing (WeightedList's entry). */
    public static final class Weighted<T> {

        public final T data;
        public final int weight;

        Weighted(T data, int weight) {
            this.data = data;
            this.weight = weight;
        }
    }

    /** WeightedList.getRandom: one by weight, or null for none. */
    public static <T> T pick(List<Weighted<T>> list, Random random) {
        int total = 0;
        for (Weighted<T> w : list) {
            total += w.weight;
        }
        if (total <= 0) {
            return null;
        }
        int r = random.nextInt(total);
        for (Weighted<T> w : list) {
            r -= w.weight;
            if (r < 0) {
                return w.data;
            }
        }
        return null;
    }

    /** Trial spawner config: spawning limits, what it spawns, its loot and ominous drops. */
    public static final class Config {

        public static final Config DEFAULT = new Config();

        public int spawnRange = 4;
        public float totalMobs = 6.0F;
        public float simultaneousMobs = 2.0F;
        public float totalMobsAddedPerPlayer = 2.0F;
        public float simultaneousMobsAddedPerPlayer = 1.0F;
        public int ticksBetweenSpawn = 40;
        public List<Weighted<NBTTagCompound>> spawnPotentials = new ArrayList<>();
        public List<Weighted<String>> lootTablesToEject = new ArrayList<>();
        public String itemsToDropWhenOminous = ITEMS_TO_DROP_WHEN_OMINOUS;

        Config() {
            this.lootTablesToEject.add(new Weighted<>(CONSUMABLES, 1));
            this.lootTablesToEject.add(new Weighted<>(KEY, 1));
        }

        public static Config fromNBT(NBTTagCompound t) {
            Config c = new Config();
            if (t.hasKey("spawn_range")) {
                c.spawnRange = t.getInteger("spawn_range");
            }
            if (t.hasKey("total_mobs")) {
                c.totalMobs = t.getFloat("total_mobs");
            }
            if (t.hasKey("simultaneous_mobs")) {
                c.simultaneousMobs = t.getFloat("simultaneous_mobs");
            }
            if (t.hasKey("total_mobs_added_per_player")) {
                c.totalMobsAddedPerPlayer = t.getFloat("total_mobs_added_per_player");
            }
            if (t.hasKey("simultaneous_mobs_added_per_player")) {
                c.simultaneousMobsAddedPerPlayer = t.getFloat("simultaneous_mobs_added_per_player");
            }
            if (t.hasKey("ticks_between_spawn")) {
                c.ticksBetweenSpawn = t.getInteger("ticks_between_spawn");
            }
            NBTTagList spawns = t.getTagList("spawn_potentials", 10);
            for (int i = 0; i < spawns.tagCount(); i++) {
                NBTTagCompound w = spawns.getCompoundTagAt(i);
                c.spawnPotentials.add(new Weighted<>(w.getCompoundTag("data"), w.hasKey("weight") ? w.getInteger("weight") : 1));
            }
            if (t.hasKey("loot_tables_to_eject", 9)) {
                c.lootTablesToEject.clear();
                NBTTagList loot = t.getTagList("loot_tables_to_eject", 10);
                for (int i = 0; i < loot.tagCount(); i++) {
                    NBTTagCompound w = loot.getCompoundTagAt(i);
                    c.lootTablesToEject.add(new Weighted<>(w.getString("data"), w.hasKey("weight") ? w.getInteger("weight") : 1));
                }
            }
            if (t.hasKey("items_to_drop_when_ominous", 8)) {
                c.itemsToDropWhenOminous = t.getString("items_to_drop_when_ominous");
            }
            return c;
        }

        public NBTTagCompound toNBT() {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("spawn_range", this.spawnRange);
            t.setFloat("total_mobs", this.totalMobs);
            t.setFloat("simultaneous_mobs", this.simultaneousMobs);
            t.setFloat("total_mobs_added_per_player", this.totalMobsAddedPerPlayer);
            t.setFloat("simultaneous_mobs_added_per_player", this.simultaneousMobsAddedPerPlayer);
            t.setInteger("ticks_between_spawn", this.ticksBetweenSpawn);
            NBTTagList spawns = new NBTTagList();
            for (Weighted<NBTTagCompound> w : this.spawnPotentials) {
                NBTTagCompound e = new NBTTagCompound();
                e.setTag("data", w.data.copy());
                e.setInteger("weight", w.weight);
                spawns.appendTag(e);
            }
            t.setTag("spawn_potentials", spawns);
            NBTTagList loot = new NBTTagList();
            for (Weighted<String> w : this.lootTablesToEject) {
                NBTTagCompound e = new NBTTagCompound();
                e.setString("data", w.data);
                e.setInteger("weight", w.weight);
                loot.appendTag(e);
            }
            t.setTag("loot_tables_to_eject", loot);
            t.setString("items_to_drop_when_ominous", this.itemsToDropWhenOminous);
            return t;
        }

        /** TrialSpawnerConfig.withSpawning: the same, spawning only the entity (its tag). */
        public Config withSpawning(NBTTagCompound entity) {
            Config c = fromNBT(toNBT());
            c.spawnPotentials.clear();
            NBTTagCompound spawnData = new NBTTagCompound();
            spawnData.setTag("entity", entity);
            c.spawnPotentials.add(new Weighted<>(spawnData, 1));
            return c;
        }

        /** calculateTargetTotalMobs. */
        public int targetTotalMobs(int additionalPlayers) {
            return (int) Math.floor(this.totalMobs + this.totalMobsAddedPerPlayer * additionalPlayers);
        }

        /** calculateTargetSimultaneousMobs. */
        public int targetSimultaneousMobs(int additionalPlayers) {
            return (int) Math.floor(this.simultaneousMobs + this.simultaneousMobsAddedPerPlayer * additionalPlayers);
        }
    }

    /** A config of 26.3's by name (as "minecraft:trial_chamber/breeze/normal"), or null. */
    public static Config named(String name) {
        Config c = NAMED.get(name);
        if (c == null) {
            JsonObject j = data().configs.get(name.indexOf(':') < 0 ? "minecraft:" + name : name);
            if (j == null) {
                return null;
            }
            c = Config.fromNBT((NBTTagCompound) toNBT(j));
            NAMED.put(name, c);
        }
        return c;
    }

    /** The names of 26.3's configs (for the world's generation to choose from). */
    public static java.util.Set<String> configNames() {
        return Collections.unmodifiableSet(data().configs.keySet());
    }

    /** JSON as NBT (26.3's CompoundTag from its JSON: whole numbers ints, others doubles). */
    static NBTBase toNBT(JsonElement j) {
        if (j.isJsonObject()) {
            NBTTagCompound t = new NBTTagCompound();
            for (Map.Entry<String, JsonElement> e : j.getAsJsonObject()
                .entrySet()) {
                t.setTag(e.getKey(), toNBT(e.getValue()));
            }
            return t;
        }
        if (j.isJsonArray()) {
            NBTTagList l = new NBTTagList();
            for (JsonElement e : (JsonArray) j) {
                l.appendTag(toNBT(e));
            }
            return l;
        }
        JsonPrimitive p = j.getAsJsonPrimitive();
        if (p.isBoolean()) {
            return new net.minecraft.nbt.NBTTagByte((byte) (p.getAsBoolean() ? 1 : 0));
        }
        if (p.isNumber()) {
            double d = p.getAsDouble();
            if (d == Math.rint(d) && !p.getAsString()
                .contains(".")) {
                long l = p.getAsLong();
                return l == (int) l ? new NBTTagInt((int) l) : new NBTTagLong(l);
            }
            return new NBTTagDouble(d);
        }
        return new NBTTagString(p.getAsString());
    }

    // ------------------------------------------------------------------ loot

    /** LootTable.getRandomItems of a table (none for a table the mod has not). */
    public static List<ItemStack> roll(String table, Random random) {
        return roll(table, random, null);
    }

    /** Rolls a loot table, skipping entries whose biome check fails here; null biome defers the check. */
    public static List<ItemStack> roll(String table, Random random, String biome) {
        List<ItemStack> out = new ArrayList<>();
        List<Pool> pools = data().loot.get(table);
        if (pools != null) {
            rollPools(pools, random, out, biome);
        }
        return out;
    }

    /** An entry's location_check at the biome (true when the biome is not known: {@link #roll(String, Random, String)}). */
    private static boolean where(Entry e, String biome) {
        return biome == null || e.biomes == null || e.biomes.ids == null || e.biomes.ids.contains(biome) != e.biomes.inverted;
    }

    private static void rollPools(List<Pool> pools, Random random, List<ItemStack> out, String biome) {
        for (Pool pool : pools) {
            if (pool.chance != null && random.nextFloat() >= pool.chance) {
                continue;
            }
            int rolls = pool.rollsMax != null && pool.rollsMax > pool.rolls
                ? pool.rolls + random.nextInt(pool.rollsMax - pool.rolls + 1)
                : pool.rolls;
            for (int i = 0; i < rolls; i++) {
                int total = 0;
                for (Entry e : pool.entries) {
                    if (where(e, biome)) {
                        total += e.weight;
                    }
                }
                if (total <= 0) {
                    continue;
                }
                int r = random.nextInt(total);
                for (Entry e : pool.entries) {
                    if (!where(e, biome)) {
                        continue;
                    }
                    r -= e.weight;
                    if (r < 0) {
                        add(e, random, out, biome);
                        break;
                    }
                }
            }
        }
    }

    private static void add(Entry e, Random random, List<ItemStack> out, String biome) {
        if (e.table != null) {
            List<Pool> pools = data().loot.get(e.table);
            if (pools != null) {
                rollPools(pools, random, out, biome);
            }
            return;
        }
        if (e.pools != null) {
            rollPools(e.pools, random, out, biome);
            return;
        }
        // set_count's uniform: Mth.nextInt(min, max)
        int count = e.min + (e.max > e.min ? random.nextInt(e.max - e.min + 1) : 0);
        if (count <= 0) {
            return;
        }
        ItemStack stack = e.container != null ? ModPotions.make(e.container, e.potion, count)
            : e.item != null ? Refs.stack(e.item, count) : null;
        if (stack == null) {
            return;
        }
        if (e.enchantments != null) {
            // SetEnchantmentsFunction: a book becomes an enchanted book that stores them
            if (stack.getItem() == Items.book) {
                stack = new ItemStack(Items.enchanted_book, stack.stackSize);
            }
            for (Map.Entry<String, Integer> en : e.enchantments.entrySet()) {
                Enchantment ench = Enchantments26.byName(en.getKey());
                if (ench != null) {
                    Enchantments26.enchant(stack, ench, en.getValue());
                }
            }
        }
        if (e.trim != null) {
            stack = ArmorTrims.withTrim(stack, e.trim[0], e.trim[1]);
            stack.stackSize = count;
        }
        if (e.amplifier != null) {
            // SetOminousBottleAmplifierFunction
            stack.setItemDamage(e.amplifier[0] + random.nextInt(e.amplifier[1] - e.amplifier[0] + 1));
        }
        if (e.instrument != null && e.instrument.length > 0) {
            // SetInstrumentFunction: HolderSet.getRandomElement
            stack.setItemDamage(e.instrument[random.nextInt(e.instrument.length)]);
        }
        if (e.damage != null && stack.isItemStackDamageable()) {
            // SetItemDamageFunction: the durability left, a part of the whole
            float left = e.damage[0] + random.nextFloat() * (e.damage[1] - e.damage[0]);
            stack.setItemDamage(MathHelper.floor_float((1.0F - left) * stack.getMaxDamage()));
        }
        if (e.levels != null) {
            // EnchantWithLevelsFunction: EnchantmentHelper.enchantItem at the levels, of the options
            int levels = e.levels[0] + random.nextInt(e.levels[1] - e.levels[0] + 1);
            stack = Enchantments26.enchantItem(random, stack, levels, Enchantments26.of(e.options));
        }
        if (e.randomEnchantment != null) {
            stack = enchantRandomly(stack, e.randomEnchantment, random);
        }
        if (e.stew != null && !e.stew.isEmpty() && com.futureold.item.ModItems.is(stack, "suspicious_stew")) {
            // SetStewEffectFunction: one of the effects at random, for its duration (seconds unless instantaneous)
            Stew st = e.stew.get(random.nextInt(e.stew.size()));
            com.futureold.content.Spec.StewEffect effect = new com.futureold.content.Spec.StewEffect();
            effect.id = st.id;
            effect.duration = (st.min + (st.max > st.min ? random.nextInt(st.max - st.min + 1) : 0)) * (st.instant ? 1 : 20);
            com.futureold.item.ItemSuspiciousStew.setEffects(stack, Collections.singletonList(effect));
        }
        if (e.explore != null) {
            // made where the loot goes (explore): a container's when its chunk is in the world
            NBTTagCompound tag = new NBTTagCompound();
            NBTTagList destination = new NBTTagList();
            for (String d : e.explore.destination) {
                destination.appendTag(new NBTTagString(d));
            }
            tag.setTag("destination", destination);
            tag.setString("decoration", e.explore.decoration);
            tag.setInteger("zoom", e.explore.zoom);
            tag.setInteger("search_radius", e.explore.searchRadius);
            tag.setBoolean("skip_existing_chunks", e.explore.skipExistingChunks);
            tag.setBoolean("require_map", e.requireMap);
            if (!stack.hasTagCompound()) {
                stack.setTagCompound(new NBTTagCompound());
            }
            stack.getTagCompound().setTag(EXPLORE, tag);
        }
        if (e.itemName != null) {
            com.futureold.item.ItemExplorerMap.setItemName(stack, e.itemName);
        }
        if (biome == null && e.biomes != null && e.biomes.ids != null) {
            // without a known place, the biome check travels with the stack and drops it there if it fails
            NBTTagCompound tag = new NBTTagCompound();
            NBTTagList ids = new NBTTagList();
            for (String id : e.biomes.ids) {
                ids.appendTag(new NBTTagString(id));
            }
            tag.setTag("biomes", ids);
            tag.setBoolean("inverted", e.biomes.inverted);
            if (!stack.hasTagCompound()) {
                stack.setTagCompound(new NBTTagCompound());
            }
            stack.getTagCompound().setTag(WHERE, tag);
        }
        out.add(stack);
    }

    /** Turns a rolled stack's exploration map into a map of the nearest structure; null if discarded. */
    public static ItemStack explore(net.minecraft.world.WorldServer world, ItemStack stack, double x, double y, double z) {
        if (stack == null || !stack.hasTagCompound()) {
            return stack;
        }
        if (stack.getTagCompound().hasKey(WHERE, 10)) {
            // the entry's location_check (LocationCheck: the biome at the place)
            NBTTagCompound where = stack.getTagCompound().getCompoundTag(WHERE);
            stack.getTagCompound().removeTag(WHERE);
            if (stack.getTagCompound().hasNoTags()) {
                stack.setTagCompound(null);
            }
            String biome = com.futureold.advancement.Biomes26.name(world, MathHelper.floor_double(x),
                MathHelper.floor_double(y), MathHelper.floor_double(z));
            boolean in = false;
            NBTTagList ids = where.getTagList("biomes", 8);
            for (int i = 0; i < ids.tagCount(); i++) {
                in |= ids.getStringTagAt(i).equals(biome);
            }
            if (in == where.getBoolean("inverted")) {
                return null;
            }
            if (!stack.hasTagCompound()) {
                return stack;
            }
        }
        if (!stack.getTagCompound().hasKey(EXPLORE, 10)) {
            return stack;
        }
        NBTTagCompound tag = stack.getTagCompound().getCompoundTag(EXPLORE);
        stack.getTagCompound().removeTag(EXPLORE);
        if (stack.getTagCompound().hasNoTags()) {
            stack.setTagCompound(null);
        }
        List<String> destination = new ArrayList<>();
        NBTTagList list = tag.getTagList("destination", 8);
        for (int i = 0; i < list.tagCount(); i++) {
            destination.add(list.getStringTagAt(i));
        }
        ItemStack out = com.futureold.item.ExplorerMaps.explore(world, stack, x, y, z, destination,
            tag.getString("decoration"), tag.getInteger("zoom"), tag.getInteger("search_radius"),
            tag.getBoolean("skip_existing_chunks"));
        return tag.getBoolean("require_map") && !com.futureold.item.ExplorerMaps.hasMap(out) ? null : out;
    }

    /** Whether a rolled stack has a map to make or a place to test ({@link #explore}). */
    public static boolean toExplore(ItemStack stack) {
        return stack != null && stack.hasTagCompound()
            && (stack.getTagCompound().hasKey(EXPLORE, 10) || stack.getTagCompound().hasKey(WHERE, 10));
    }

    /** Puts a random enchantment from the options on the item; a book becomes an enchanted book. */
    private static ItemStack enchantRandomly(ItemStack stack, List<String> options, Random random) {
        boolean book = stack.getItem() == Items.book;
        List<Enchantment> can = new ArrayList<>();
        for (Enchantment ench : Enchantments26.of(options)) {
            if (book || ench.canApply(stack)) {
                can.add(ench);
            }
        }
        if (can.isEmpty()) {
            return stack;
        }
        Enchantment ench = can.get(random.nextInt(can.size()));
        int level = ench.getMinLevel() + random.nextInt(Math.max(1, ench.getMaxLevel() - ench.getMinLevel() + 1));
        if (book) {
            stack = new ItemStack(Items.enchanted_book, stack.stackSize);
        }
        Enchantments26.enchant(stack, ench, level);
        return stack;
    }

    /** Equips the mob from a table, one item per slot, with the table's drop chances. */
    public static void equip(EntityLiving mob, NBTTagCompound equipment, Random random) {
        List<ItemStack> items = roll(equipment.getString("loot_table"), random);
        boolean[] used = new boolean[5];
        for (ItemStack stack : items) {
            int slot = EntityLiving.getArmorPosition(stack);
            if (used[slot]) {
                continue;
            }
            ItemStack one = stack.copy();
            one.stackSize = Math.min(one.stackSize, slot == 0 ? one.getMaxStackSize() : 1);
            mob.setCurrentItemOrArmor(slot, one);
            Float chance = dropChance(equipment, slot);
            if (chance != null) {
                mob.setEquipmentDropChance(slot, chance);
            }
            used[slot] = true;
        }
    }

    private static final String[] SLOT_NAMES = { "mainhand", "feet", "legs", "chest", "head" };

    private static Float dropChance(NBTTagCompound equipment, int slot) {
        if (!equipment.hasKey("slot_drop_chances")) {
            return null;
        }
        if (equipment.hasKey("slot_drop_chances", 10)) {
            NBTTagCompound by = equipment.getCompoundTag("slot_drop_chances");
            return by.hasKey(SLOT_NAMES[slot]) ? by.getFloat(SLOT_NAMES[slot]) : null;
        }
        return equipment.getFloat("slot_drop_chances");
    }

    // ------------------------------------------------------------------ entities

    /** 1.7.10 entity name of a vanilla mob by its 26.3 id, or null. */
    public static String entityName(String id) {
        return data().entities.get(id);
    }

    /** Creates an entity from spawn data, not yet in the world; null for an unknown id. */
    public static Entity create(World world, NBTTagCompound entityTag) {
        String id = entityTag.getString("id");
        if (id.isEmpty()) {
            return null;
        }
        Entity e;
        ItemModSpawnEgg egg = id.startsWith("minecraft:") ? ItemModSpawnEgg.ofMob(id.substring("minecraft:".length())) : null;
        if (egg != null) {
            e = egg.create(world);
        } else {
            String name = data().entities.get(id);
            e = EntityList.createEntityByName(name != null ? name : id, world);
        }
        if (e == null) {
            return null;
        }
        if (entityTag.func_150296_c()
            .size() > 1) {
            NBTTagCompound own = new NBTTagCompound();
            e.writeToNBT(own);
            for (Object k : entityTag.func_150296_c()) {
                String key = (String) k;
                if (!key.equals("id") && !key.equals("Pos")) {
                    own.setTag(key, entityTag.getTag(key)
                        .copy());
                }
            }
            e.readFromNBT(own);
        }
        return e;
    }

    /** After onSpawnWithEgg of a spawn data's entity of the mod's egg: the egg's kind (a horse's, a wither skeleton). */
    public static void finishSpawn(Entity e, NBTTagCompound entityTag) {
        String id = entityTag.getString("id");
        ItemModSpawnEgg egg = id.startsWith("minecraft:") ? ItemModSpawnEgg.ofMob(id.substring("minecraft:".length())) : null;
        if (egg != null) {
            egg.finishSpawn(e);
        }
    }

    /** The entity id (26.3's where the game knows it) a spawn egg makes, or null for no egg. */
    public static String eggEntity(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        if (stack.getItem() instanceof ItemModSpawnEgg) {
            return "minecraft:" + ((ItemModSpawnEgg) stack.getItem()).mob();
        }
        if (stack.getItem() != Items.spawn_egg) {
            return null;
        }
        String name = EntityList.getStringFromID(stack.getItemDamage());
        if (name == null) {
            return null;
        }
        for (Map.Entry<String, String> e : data().entities.entrySet()) {
            if (e.getValue()
                .equals(name)) {
                return e.getKey();
            }
        }
        return name;
    }

    // ------------------------------------------------------------------ spawn eggs on spawners

    /** Spawn egg used on a spawner sets its mob and is used up outside creative. */
    public static final class Eggs {

        @SubscribeEvent
        public void onInteract(PlayerInteractEvent event) {
            if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK || event.world.isRemote) {
                return;
            }
            EntityPlayer player = event.entityPlayer;
            ItemStack stack = player.getCurrentEquippedItem();
            String id = eggEntity(stack);
            if (id == null) {
                return;
            }
            TileEntity te = event.world.getTileEntity(event.x, event.y, event.z);
            if (te instanceof TrialSpawner) {
                NBTTagCompound entity = new NBTTagCompound();
                entity.setString("id", id);
                ((TrialSpawner) te).overrideEntityToSpawn(entity);
            } else if (te instanceof TileEntityMobSpawner) {
                setVanillaEntity(event.world, ((TileEntityMobSpawner) te).func_145881_a(), stack);
            } else {
                return;
            }
            event.world.markBlockForUpdate(event.x, event.y, event.z);
            Vibrations.emit(event.world, event.x + 0.5D, event.y + 0.5D, event.z + 0.5D, 11, player);
            if (!player.capabilities.isCreativeMode) {
                stack.stackSize--;
            }
            event.setCanceled(true);
        }
    }

    /** Sets a vanilla spawner's single mob from an egg, keeping the egg's variant in its spawn data. */
    private static void setVanillaEntity(World world, MobSpawnerBaseLogic logic, ItemStack egg) {
        NBTTagCompound tag = new NBTTagCompound();
        logic.writeToNBT(tag);
        tag.removeTag("SpawnPotentials");
        tag.removeTag("SpawnData");
        String name;
        if (egg.getItem() instanceof ItemModSpawnEgg) {
            Entity e = ((ItemModSpawnEgg) egg.getItem()).create(world);
            name = e == null ? null : EntityList.getEntityString(e);
            if (e instanceof net.minecraft.entity.passive.EntityHorse
                && ((net.minecraft.entity.passive.EntityHorse) e).getHorseType() > 0) {
                NBTTagCompound kind = new NBTTagCompound();
                kind.setInteger("Type", ((net.minecraft.entity.passive.EntityHorse) e).getHorseType());
                tag.setTag("SpawnData", kind);
            } else if (e instanceof net.minecraft.entity.monster.EntitySkeleton
                && ((net.minecraft.entity.monster.EntitySkeleton) e).getSkeletonType() == 1) {
                NBTTagCompound kind = new NBTTagCompound();
                kind.setByte("SkeletonType", (byte) 1);
                NBTTagList equipment = new NBTTagList();
                equipment.appendTag(new ItemStack(Items.stone_sword).writeToNBT(new NBTTagCompound()));
                for (int i = 0; i < 4; i++) {
                    equipment.appendTag(new NBTTagCompound());
                }
                kind.setTag("Equipment", equipment);
                tag.setTag("SpawnData", kind);
            }
        } else {
            name = EntityList.getStringFromID(egg.getItemDamage());
        }
        if (name == null) {
            return;
        }
        tag.setString("EntityId", name);
        logic.readFromNBT(tag);
    }
}
