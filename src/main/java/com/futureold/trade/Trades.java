package com.futureold.trade;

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
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;
import com.futureold.item.ArmorTrims;
import com.futureold.item.ItemSuspiciousStew;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Villager and wandering trader trades from trades.json. */
public final class Trades {

    /** The file's root: the villager types, the professions (registry order), the trade sets by key. */
    public static final class Data {

        public List<String> types = Collections.emptyList();
        public List<Profession> professions = Collections.emptyList();
        public Map<String, TradeSet> sets = Collections.emptyMap();
    }

    /** A profession: its id, its job sites (block references), its trade set of each level. */
    public static final class Profession {

        public String id;
        public List<String> job_sites = Collections.emptyList();
        public Map<String, String> trades = Collections.emptyMap();
    }

    /** TradeSet: how many offers (a provider), whether one trade may give more, the trades. */
    public static final class TradeSet {

        public JsonElement amount;
        public boolean allow_duplicates;
        public List<Trade> trades = Collections.emptyList();
    }

    /** VillagerTrade. */
    public static final class Trade {

        public String id;
        public Cost wants;
        public Cost additional_wants;
        public Cost gives;
        public List<JsonObject> modifiers = Collections.emptyList();
        public JsonElement max_uses;
        public JsonElement xp;
        public float reputation_discount;
        /** merchant_predicate: the villager types it is made by, or null for any merchant. */
        public List<String> types;
        public List<String> double_price;
    }

    /** TradeCost (and the result): an item reference, its count (a provider). */
    public static final class Cost {

        public String item;
        public JsonElement count;
    }

    private static Data data;

    private Trades() {}

    public static Data data() {
        if (data == null) {
            try (InputStream in = Trades.class.getResourceAsStream("/assets/futureold/trades.json")) {
                data = new Gson().fromJson(new InputStreamReader(in, "UTF-8"), Data.class);
            } catch (Exception e) {
                FutureOld.LOGGER.error("trades.json", e);
                data = new Data();
            }
        }
        return data;
    }

    /** The trade set of a key, or null. */
    public static TradeSet set(String key) {
        return key == null ? null : data().sets.get(key);
    }

    // ------------------------------------------------------------------ providers

    /** A ContextIntProvider of the trades: a number, constant, uniform, binomial, add. */
    public static int getInt(JsonElement p, Random random, int fallback) {
        if (p == null || p.isJsonNull()) {
            return fallback;
        }
        if (p.isJsonPrimitive()) {
            return p.getAsInt();
        }
        JsonObject o = p.getAsJsonObject();
        String type = o.get("type")
            .getAsString();
        switch (type.substring(type.indexOf(':') + 1)) {
            case "constant":
                return o.get("value")
                    .getAsInt();
            case "uniform":
                return Enchantments26.nextInt(random, getInt(o.get("min"), random, 0), getInt(o.get("max"), random, 0));
            case "binomial": {
                int n = getInt(o.get("n"), random, 0);
                float chance = o.get("p")
                    .getAsFloat();
                int count = 0;
                for (int i = 0; i < n; i++) {
                    if (random.nextFloat() < chance) {
                        count++;
                    }
                }
                return count;
            }
            case "add": {
                long sum = 0;
                for (JsonElement e : o.getAsJsonArray("inputs")) {
                    sum += getInt(e, random, 0);
                }
                return (int) sum;
            }
            default:
                throw new IllegalArgumentException("trades.json: provider " + type);
        }
    }

    // ------------------------------------------------------------------ offers

    /** Adds random offers from a trade set to the merchant. */
    public static void addOffersFromTradeSet(Random random, String villagerType, MerchantOffers offers, String key,
        Entity merchant) {
        TradeSet set = set(key);
        if (set == null) {
            return;
        }
        int number = getInt(set.amount, random, 0);
        List<Trade> potential = new ArrayList<>(set.trades);
        int found = 0;
        while (found < number && !potential.isEmpty()) {
            int roll = random.nextInt(potential.size());
            Trade trade = set.allow_duplicates ? potential.get(roll) : potential.remove(roll);
            MerchantOffer offer = getOffer(trade, random, villagerType, merchant);
            if (offer == null) {
                if (set.allow_duplicates) {
                    potential.remove(roll);
                }
            } else {
                offers.add(offer);
                found++;
            }
        }
    }

    /** Builds the offer of a trade, or null. */
    public static MerchantOffer getOffer(Trade t, Random random, String villagerType, Entity merchant) {
        if (t.types != null && (villagerType == null || !t.types.contains(villagerType))) {
            return null;
        }
        ItemStack result = Refs.stack(t.gives.item, getInt(t.gives.count, random, 1));
        if (result == null) {
            return null;
        }
        Integer additionalTradeCost = null;
        for (JsonObject m : t.modifiers) {
            Modified r = modify(m, result, random, merchant);
            if (r == null) {
                return null;
            }
            result = r.stack;
            if (r.additionalCost != null) {
                additionalTradeCost = r.additionalCost;
            }
        }
        int additionalCost = additionalTradeCost == null ? 0 : additionalTradeCost;
        if (t.double_price != null) {
            for (Enchantment e : Enchantments26.of(t.double_price)) {
                if (result.getItem() == Items.enchanted_book && Enchantments26.has(result, e)) {
                    additionalCost *= 2;
                    break;
                }
            }
        }
        ItemCost costA = toItemCost(t.wants, random, additionalCost);
        if (costA == null || costA.count() < 1) {
            return null;
        }
        ItemCost costB = null;
        if (t.additional_wants != null) {
            costB = toItemCost(t.additional_wants, random, 0);
            if (costB == null || costB.count() < 1) {
                return null;
            }
        }
        return new MerchantOffer(costA, costB, result, Math.max(getInt(t.max_uses, random, 4), 1),
            Math.max(getInt(t.xp, random, 1), 0), Math.max(t.reputation_discount, 0.0F));
    }

    /** TradeCost.toItemCost: its count and the additional cost, up to the item's stack. */
    private static ItemCost toItemCost(Cost c, Random random, int additionalCost) {
        ItemStack s = Refs.stack(c.item, 1);
        if (s == null) {
            return null;
        }
        int count = Enchantments26.clamp(getInt(c.count, random, 1) + additionalCost, 0, s.getMaxStackSize());
        return new ItemCost(s.getItem(), s.getItemDamage(), count);
    }

    private static final class Modified {

        final ItemStack stack;
        final Integer additionalCost;

        Modified(ItemStack stack, Integer additionalCost) {
            this.stack = stack;
            this.additionalCost = additionalCost;
        }
    }

    private static List<String> strings(JsonObject m, String key) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : m.getAsJsonArray(key)) {
            out.add(e.getAsString());
        }
        return out;
    }

    /** One of the trade's item modifiers (LootItemFunction): the stack it makes, or null for a discarded trade. */
    private static Modified modify(JsonObject m, ItemStack stack, Random random, Entity merchant) {
        String type = m.get("type")
            .getAsString();
        boolean costs = m.has("cost") && m.get("cost")
            .getAsBoolean();
        switch (type) {
            case "enchant_with_levels": {
                // EnchantWithLevelsFunction: the item enchanted at the levels, which are its additional cost
                int levels = getInt(m.get("levels"), random, 0);
                ItemStack out = Enchantments26.enchantItem(random, stack, levels, Enchantments26.of(strings(m, "options")));
                return new Modified(out, costs && levels > 0 ? levels : null);
            }
            case "enchant_randomly": {
                // EnchantRandomlyFunction: one of the options (compatible with the item unless a book or not asked)
                boolean book = stack.getItem() == Items.book;
                boolean check = !book && (!m.has("only_compatible") || m.get("only_compatible")
                    .getAsBoolean());
                List<Enchantment> candidates = new ArrayList<>();
                for (Enchantment e : Enchantments26.of(strings(m, "options"))) {
                    if (!check || e.canApply(stack)) {
                        candidates.add(e);
                    }
                }
                if (candidates.isEmpty()) {
                    return new Modified(stack, null);
                }
                Enchantment e = candidates.get(random.nextInt(candidates.size()));
                int level = Enchantments26.randomLevel(random, e);
                ItemStack out = book ? new ItemStack(Items.enchanted_book) : stack;
                Enchantments26.enchant(out, e, level);
                Integer cost = costs ? 2 + random.nextInt(5 + level * 10) + 3 * level : null;
                return new Modified(out, cost);
            }
            case "require": {
                // filtered with on_fail discard: the enchantment or color the modifiers before gave
                String component = m.get("component")
                    .getAsString();
                boolean ok;
                switch (component) {
                    case "enchantments":
                        ok = stack.isItemEnchanted();
                        break;
                    case "map_id":
                        ok = com.futureold.item.ExplorerMaps.hasMap(stack);
                        break;
                    case "stored_enchantments": {
                        net.minecraft.nbt.NBTTagList l = stack.getItem() == Items.enchanted_book
                            ? Items.enchanted_book.func_92110_g(stack)
                            : null;
                        ok = l != null && l.tagCount() > 0;
                        break;
                    }
                    default:
                        ok = ArmorTrims.color(stack) >= 0;
                        break;
                }
                return ok ? new Modified(stack, null) : null;
            }
            case "exploration_map": {
                // ExplorationMapFunction: a map of the nearest structure from the merchant (none without an origin)
                if (merchant == null || !(merchant.worldObj instanceof WorldServer)) {
                    return new Modified(stack, null);
                }
                List<String> destination = strings(m, "destination");
                ItemStack out = com.futureold.item.ExplorerMaps.explore(
                    (WorldServer) merchant.worldObj,
                    stack,
                    merchant.posX,
                    merchant.posY,
                    merchant.posZ,
                    destination,
                    m.get("decoration")
                        .getAsString(),
                    m.get("zoom")
                        .getAsInt(),
                    m.get("search_radius")
                        .getAsInt(),
                    m.get("skip_existing_chunks")
                        .getAsBoolean());
                return new Modified(out, null);
            }
            case "set_random_dyes": {
                // SetRandomDyesFunction: that many dyes of any of the 16 colors
                int rolls = getInt(m.get("count"), random, 0);
                if (rolls <= 0) {
                    return new Modified(stack, null);
                }
                List<Integer> dyes = new ArrayList<>(rolls);
                for (int i = 0; i < rolls; i++) {
                    dyes.add(random.nextInt(16));
                }
                return new Modified(ArmorTrims.applyDyes(stack, dyes), null);
            }
            case "set_stew_effect": {
// Suspicious stew effect, duration in seconds
                JsonArray effects = m.getAsJsonArray("effects");
                if (effects.size() == 0) {
                    return new Modified(stack, null);
                }
                JsonObject e = effects.get(random.nextInt(effects.size()))
                    .getAsJsonObject();
                Spec.StewEffect s = new Spec.StewEffect();
                s.id = e.get("id")
                    .getAsString();
                boolean instant = e.has("instant") && e.get("instant")
                    .getAsBoolean();
                s.duration = getInt(e.get("duration"), random, 0) * (instant ? 1 : 20);
                ItemSuspiciousStew.setEffects(stack, Collections.singletonList(s));
                return new Modified(stack, null);
            }
            case "set_random_potion": {
                // SetRandomPotionFunction: one of the potions (item/ModPotions: 1.7.10's damage, or the mod's)
                JsonArray potions = m.getAsJsonArray("potions");
                if (potions.size() > 0) {
                    stack = com.futureold.item.ModPotions.withPotion(
                        stack,
                        potions.get(random.nextInt(potions.size()))
                            .getAsString());
                }
                return new Modified(stack, null);
            }
            default:
                throw new IllegalArgumentException("trades.json: modifier " + type);
        }
    }

    // ------------------------------------------------------------------ professions and types

    private static Map<String, Integer> professionIndex;

    /** The index of a profession by id (VillagerProfession's registry order), or -1. */
    public static int profession(String id) {
        if (professionIndex == null) {
            Map<String, Integer> m = new HashMap<>();
            List<Profession> ps = data().professions;
            for (int i = 0; i < ps.size(); i++) {
                m.put(ps.get(i).id, i);
            }
            professionIndex = m;
        }
        Integer i = professionIndex.get(id);
        return i == null ? -1 : i;
    }

    public static Profession profession(int index) {
        List<Profession> ps = data().professions;
        return index >= 0 && index < ps.size() ? ps.get(index) : ps.get(0);
    }

    public static int professionCount() {
        return data().professions.size();
    }

    /** A villager type's id by index (VillagerType: desert, jungle, plains, savanna, snow, swamp, taiga). */
    public static String type(int index) {
        List<String> ts = data().types;
        return index >= 0 && index < ts.size() ? ts.get(index) : "plains";
    }

    public static int type(String id) {
        int i = data().types.indexOf(id);
        return i < 0 ? data().types.indexOf("plains") : i;
    }
}
