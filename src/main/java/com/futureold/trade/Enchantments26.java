package com.futureold.trade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.WeightedRandom;

import com.futureold.FutureOld;
import com.futureold.item.VanillaEnchantments;

/** Enchantments by 26.3 name, and 26.3's enchanting algorithm using 1.7.10's data. */
public final class Enchantments26 {

    private static final Map<String, Integer> VANILLA = new HashMap<>();

    static {
        String[] names = { "protection", "fire_protection", "feather_falling", "blast_protection",
            "projectile_protection", "respiration", "aqua_affinity", "thorns" };
        for (int i = 0; i < names.length; i++) {
            VANILLA.put(names[i], i);
        }
        VANILLA.put("sharpness", 16);
        VANILLA.put("smite", 17);
        VANILLA.put("bane_of_arthropods", 18);
        VANILLA.put("knockback", 19);
        VANILLA.put("fire_aspect", 20);
        VANILLA.put("looting", 21);
        VANILLA.put("efficiency", 32);
        VANILLA.put("silk_touch", 33);
        VANILLA.put("unbreaking", 34);
        VANILLA.put("fortune", 35);
        VANILLA.put("power", 48);
        VANILLA.put("punch", 49);
        VANILLA.put("flame", 50);
        VANILLA.put("infinity", 51);
        VANILLA.put("luck_of_the_sea", 61);
        VANILLA.put("lure", 62);
    }

    private Enchantments26() {}

    /** The enchantment of a 26.3 name, or null. */
    public static Enchantment byName(String name) {
        Integer id = VANILLA.get(name);
        if (id != null) {
            return Enchantment.enchantmentsList[id];
        }
        // Sweeping Edge is Modern Poses' (combat/EnchantmentSweeping)
        String key = "sweeping_edge".equals(name) ? "enchantment.modernposes.sweeping"
            : "enchantment." + FutureOld.MOD_ID + "." + name;
        for (Enchantment e : Enchantment.enchantmentsList) {
            if (e != null && key.equals(e.getName())) {
                return e;
            }
        }
        return null;
    }

    /** The enchantments of 26.3 names the game has. */
    public static List<Enchantment> of(List<String> names) {
        List<Enchantment> out = new ArrayList<>();
        if (names != null) {
            for (String n : names) {
                Enchantment e = byName(n);
                if (e != null) {
                    out.add(e);
                }
            }
        }
        return out;
    }

    /** EnchantmentHelper.enchantItem: the item enchanted at a cost from the set (a book becomes an enchanted book). */
    public static ItemStack enchantItem(Random random, ItemStack stack, int cost, List<Enchantment> options) {
        List<EnchantmentData> list = selectEnchantment(random, stack, cost, options);
        if (stack.getItem() == Items.book) {
            stack = new ItemStack(Items.enchanted_book);
        }
        for (EnchantmentData d : list) {
            enchant(stack, d.enchantmentobj, d.enchantmentLevel);
        }
        return stack;
    }

    /** ItemStack.enchant: an enchanted book stores it. */
    public static void enchant(ItemStack stack, Enchantment e, int level) {
        if (stack.getItem() == Items.enchanted_book) {
            Items.enchanted_book.addEnchantment(stack, new EnchantmentData(e, level));
        } else {
            stack.addEnchantment(e, level);
        }
    }

    /** EnchantmentHelper.selectEnchantment. */
    public static List<EnchantmentData> selectEnchantment(Random random, ItemStack stack, int cost,
        List<Enchantment> source) {
        List<EnchantmentData> results = new ArrayList<>();
        int value = stack.getItem()
            .getItemEnchantability(stack);
        if (value <= 0) {
            return results;
        }
        cost += 1 + random.nextInt(value / 4 + 1) + random.nextInt(value / 4 + 1);
        float deviation = (random.nextFloat() + random.nextFloat() - 1.0F) * 0.15F;
        cost = Math.max(Math.round(cost + cost * deviation), 1);
        List<EnchantmentData> available = getAvailableEnchantmentResults(cost, stack, source);
        if (!available.isEmpty()) {
            results.add((EnchantmentData) WeightedRandom.getRandomItem(random, available));
            while (random.nextInt(50) <= cost) {
                if (!results.isEmpty()) {
                    filterCompatibleEnchantments(available, results.get(results.size() - 1));
                }
                if (available.isEmpty()) {
                    break;
                }
                results.add((EnchantmentData) WeightedRandom.getRandomItem(random, available));
                cost /= 2;
            }
        }
        return results;
    }

    private static void filterCompatibleEnchantments(List<EnchantmentData> list, EnchantmentData last) {
        Iterator<EnchantmentData> it = list.iterator();
        while (it.hasNext()) {
            Enchantment e = it.next().enchantmentobj;
            if (!compatible(last.enchantmentobj, e)) {
                it.remove();
            }
        }
    }

    /** Enchantment.areCompatible: neither excludes the other (and not the same). */
    public static boolean compatible(Enchantment a, Enchantment b) {
        return a != b && a.canApplyTogether(b) && b.canApplyTogether(a);
    }

    /** Enchantments from the set that fit the item, each at the highest level the cost allows. */
    private static List<EnchantmentData> getAvailableEnchantmentResults(int cost, ItemStack stack,
        List<Enchantment> source) {
        List<EnchantmentData> out = new ArrayList<>();
        boolean book = stack.getItem() == Items.book;
        for (Enchantment e : source) {
            if (book || e.canApplyAtEnchantingTable(stack) || !e.isAllowedOnBooks() && e.canApply(stack)) {
                for (int level = e.getMaxLevel(); level >= e.getMinLevel(); level--) {
                    if (cost >= e.getMinEnchantability(level) && cost <= VanillaEnchantments.maxCost(e, level)) {
                        out.add(new EnchantmentData(e, level));
                        break;
                    }
                }
            }
        }
        return out;
    }

    /** Mth.nextInt. */
    static int nextInt(Random random, int min, int max) {
        return min >= max ? min : random.nextInt(max - min + 1) + min;
    }

    /** A level for EnchantRandomlyFunction (Mth.nextInt of its min and max). */
    public static int randomLevel(Random random, Enchantment e) {
        return nextInt(random, e.getMinLevel(), e.getMaxLevel());
    }

    /** Whether the item carries the enchantment (on it, or stored in a book). */
    public static boolean has(ItemStack stack, Enchantment e) {
        net.minecraft.nbt.NBTTagList list = stack.getItem() == Items.enchanted_book
            ? Items.enchanted_book.func_92110_g(stack)
            : stack.getEnchantmentTagList();
        if (list == null) {
            return false;
        }
        for (int i = 0; i < list.tagCount(); i++) {
            if (list.getCompoundTagAt(i)
                .getShort("id") == e.effectId) {
                return true;
            }
        }
        return false;
    }

    static int clamp(int v, int lo, int hi) {
        return MathHelper.clamp_int(v, lo, hi);
    }
}
