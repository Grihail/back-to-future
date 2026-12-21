package com.futureold.recipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.futureold.content.Refs;
import com.futureold.content.Spec;

/** Stonecutter, blast furnace and smoker recipes from recipes.json. */
public final class Workstations {

    private static Map<String, List<ItemStack>> stonecutting;
    private static Map<String, Spec.Smelting> blasting;
    private static Map<String, Spec.Smelting> smoking;
    /** All of them as input and result, in the file's order (recipe viewers). */
    private static List<ItemStack[]> stonecuttingList, blastingList, smokingList;

    private Workstations() {}

    private static String key(ItemStack s) {
        return Item.getIdFromItem(s.getItem()) + ":" + s.getItemDamage();
    }

    private static synchronized void load() {
        if (stonecutting != null) {
            return;
        }
        Spec.RecipeSpec spec = Spec.recipes();
        stonecutting = new HashMap<>();
        stonecuttingList = pairs(spec.stonecutting);
        for (ItemStack[] r : stonecuttingList) {
            stonecutting.computeIfAbsent(key(r[0]), k -> new ArrayList<>())
                .add(r[1]);
        }
        blasting = byInput(spec.blasting);
        smoking = byInput(spec.smoking);
        blastingList = pairs(spec.blasting);
        smokingList = pairs(spec.smoking);
    }

    private static List<ItemStack[]> pairs(List<Spec.Smelting> list) {
        List<ItemStack[]> out = new ArrayList<>();
        for (Spec.Smelting r : list) {
            ItemStack in = Refs.stack(r.input, 1);
            ItemStack result = Refs.stack(r.result, r.count);
            if (in != null && result != null) {
                out.add(new ItemStack[] { in, result });
            }
        }
        return Collections.unmodifiableList(out);
    }

    private static Map<String, Spec.Smelting> byInput(List<Spec.Smelting> list) {
        Map<String, Spec.Smelting> out = new HashMap<>();
        for (Spec.Smelting r : list) {
            ItemStack in = Refs.stack(r.input, 1);
            if (in != null && Refs.stack(r.result, 1) != null) {
                out.put(key(in), r);
            }
        }
        return out;
    }

    /** What the stonecutter makes of an item, or none. */
    public static List<ItemStack> stonecutting(ItemStack in) {
        load();
        List<ItemStack> l = in == null ? null : stonecutting.get(key(in));
        return l == null ? Collections.<ItemStack>emptyList() : l;
    }

    /** Every stonecutting recipe: input and result (copy them before changing). */
    public static List<ItemStack[]> stonecuttingRecipes() {
        load();
        return stonecuttingList;
    }

    /** Every blast furnace (blast) or smoker recipe: input and result (copy them before changing). */
    public static List<ItemStack[]> cookingRecipes(boolean blast) {
        load();
        return blast ? blastingList : smokingList;
    }

    /** What a blast furnace (blast) or a smoker cooks an item into, or null. */
    public static ItemStack cooked(ItemStack in, boolean blast) {
        load();
        Spec.Smelting r = in == null ? null : (blast ? blasting : smoking).get(key(in));
        return r == null ? null : Refs.stack(r.result, r.count);
    }

}
