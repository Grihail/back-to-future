package com.futureold.compat.nei;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;

import com.futureold.content.Refs;
import com.futureold.item.ModItems;
import com.futureold.item.ModPotions;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.recipe.BrewingRecipeHandler;

/** NEI handler for lingering potions and the mod's own potions that 1.7.10's potion bits can't hold. */
public class LingeringBrewingHandler extends BrewingRecipeHandler {

    private static Item lingering;
    private static ItemStack breath;
    private static final List<BrewingRecipe> custom = new ArrayList<>();

    /** Call once NEI has found vanilla's brewing (before plugins load). */
    static void addRecipes() {
        ItemStack l = ModItems.stack("lingering_potion", 1);
        breath = ModItems.stack("dragon_breath", 1);
        if (l == null || breath == null) {
            return;
        }
        lingering = l.getItem();
        List<BrewingRecipe> vanilla = new ArrayList<>(apotions);
        TreeSet<Integer> splash = new TreeSet<>();
        for (BrewingRecipe r : vanilla) {
            int pre = r.precursorPotion.item.getItemDamage(), out = r.result.item.getItemDamage();
            if (r.result.item.getItem() != Items.potionitem || !ItemPotion.isSplash(out)) {
                continue;
            }
            splash.add(out);
            if (r.precursorPotion.item.getItem() == Items.potionitem && ItemPotion.isSplash(pre)) {
                apotions.add(
                    new BrewingRecipe(
                        r.ingredient.item.copy(),
                        new ItemStack(lingering, 1, pre),
                        new ItemStack(lingering, 1, out)));
            }
        }
        for (int d : splash) {
            apotions
                .add(new BrewingRecipe(breath.copy(), new ItemStack(Items.potionitem, 1, d), new ItemStack(lingering, 1, d)));
        }
        for (ModPotions.Brew b : ModPotions.data().brewing) {
            ItemStack in = ModPotions.make(b.input, b.input_potion, 1);
            ItemStack out = ModPotions.make(b.output, b.output_potion, 1);
            ItemStack reagent = Refs.stack(b.reagent, 1);
            if (in != null && out != null && reagent != null) {
                custom.add(new BrewingRecipe(reagent, in, out));
            }
        }
        for (String p : ModPotions.data().custom.keySet()) {
            ItemStack in = ModPotions.make("splash_potion", p, 1);
            ItemStack out = ModPotions.make("lingering_potion", p, 1);
            if (in != null && out != null) {
                custom.add(new BrewingRecipe(breath.copy(), in, out));
            }
        }
    }

    /** The potions of the mod's recipes, for NEI's item list (its list has only 1.7.10's damage). */
    static void addItems() {
        for (String c : new String[] { "potion", "splash_potion", "lingering_potion", "tipped_arrow" }) {
            for (String p : ModPotions.data().custom.keySet()) {
                ItemStack s = ModPotions.make(c, p, 1);
                if (s != null) {
                    codechicken.nei.api.API.addItemListEntry(s);
                }
            }
        }
    }

    /** The same stack to these recipes: a potion by its potion, the rest by item and damage. */
    private static boolean same(ItemStack a, ItemStack b) {
        String pa = ModPotions.container(a) != null ? ModPotions.potionOf(a) : null;
        String pb = ModPotions.container(b) != null ? ModPotions.potionOf(b) : null;
        if (pa != null || pb != null) {
            return a.getItem() == b.getItem() && pa != null && pa.equals(pb)
                && ItemPotion.isSplash(a.getItemDamage()) == ItemPotion.isSplash(b.getItemDamage());
        }
        return NEIServerUtils.areStacksSameType(a, b);
    }

    private static boolean customLookup(ItemStack s) {
        return s != null && (ModPotions.customPotion(s) != null || ModPotions.isReagent(s)
            || NEIServerUtils.areStacksSameType(s, breath));
    }

    private static boolean ours(ItemStack s) {
        return lingering != null && s != null
            && (s.getItem() == lingering || NEIServerUtils.areStacksSameType(s, breath));
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (BrewingRecipe r : custom) {
            if (same(r.result.item, result)) {
                this.arecipes.add(new CachedBrewingRecipe(r));
            }
        }
        if (!ours(result) || ModPotions.customPotion(result) != null) {
            return;
        }
        for (BrewingRecipe r : new ArrayList<>(apotions)) {
            if (NEIServerUtils.areStacksSameType(r.result.item, result)) {
                this.arecipes.add(new CachedBrewingRecipe(r));
            }
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        if (customLookup(ingredient) || ModPotions.container(ingredient) != null) {
            for (BrewingRecipe r : custom) {
                if (same(r.ingredient.item, ingredient) || same(r.precursorPotion.item, ingredient)) {
                    this.arecipes.add(new CachedBrewingRecipe(r));
                }
            }
        }
        if (!ours(ingredient) || ModPotions.customPotion(ingredient) != null) {
            return;
        }
        for (BrewingRecipe r : new ArrayList<>(apotions)) {
            if (NEIServerUtils.areStacksSameType(r.ingredient.item, ingredient)
                || NEIServerUtils.areStacksSameType(r.precursorPotion.item, ingredient)) {
                this.arecipes.add(new CachedBrewingRecipe(r));
            }
        }
    }
}
