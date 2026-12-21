package com.futureold.recipe;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import com.futureold.content.Refs;
import com.futureold.content.Spec;

/** Smithing table recipes: template, base and addition; the result keeps the base's data. */
public final class Smithing {

    /** A smithing_transform recipe; ingredients are items or ore dictionary names. */
    public static final class Recipe {

        public final Object template, base, addition;
        public final ItemStack result;

        Recipe(Object template, Object base, Object addition, ItemStack result) {
            this.template = template;
            this.base = base;
            this.addition = addition;
            this.result = result;
        }
    }

    private static List<Recipe> recipes;

    private Smithing() {}

    private static synchronized List<Recipe> recipes() {
        if (recipes == null) {
            List<Recipe> list = new ArrayList<>();
            for (Spec.Smithing r : Spec.recipes().smithing) {
                Object t = ingredient(r.template), b = ingredient(r.base), a = ingredient(r.addition);
                ItemStack out = Refs.stack(r.result, 1);
                if (t != null && b != null && a != null && out != null) {
                    list.add(new Recipe(t, b, a, out));
                }
            }
            recipes = list;
        }
        return recipes;
    }

    /** Every smithing_transform recipe (smithing_trim is ArmorTrims'). */
    public static List<Recipe> all() {
        return java.util.Collections.unmodifiableList(recipes());
    }

    private static Object ingredient(String ref) {
        return ref.startsWith("ore:") ? ref.substring(4) : Refs.stack(ref, 1);
    }

    private static boolean matches(Object ingredient, ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (ingredient instanceof String) {
            for (ItemStack s : OreDictionary.getOres((String) ingredient)) {
                if (OreDictionary.itemMatches(s, stack, false)) {
                    return true;
                }
            }
            return false;
        }
        ItemStack s = (ItemStack) ingredient;
        return s.getItem() == stack.getItem() && s.getItemDamage() == stack.getItemDamage()
            || s.getItem() == stack.getItem() && stack.isItemStackDamageable();
    }

    /** RecipePropertySet.SMITHING_TEMPLATE / BASE / ADDITION: what a slot takes. */
    public static boolean isTemplate(ItemStack s) {
        if (com.futureold.item.ArmorTrims.patternOf(s) != null) {
            return true;
        }
        for (Recipe r : recipes()) {
            if (matches(r.template, s)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBase(ItemStack s) {
        if (com.futureold.item.ArmorTrims.isTrimmable(s)) {
            return true;
        }
        for (Recipe r : recipes()) {
            if (matches(r.base, s)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isAddition(ItemStack s) {
        if (com.futureold.item.ArmorTrims.materialOf(s) != null) {
            return true;
        }
        for (Recipe r : recipes()) {
            if (matches(r.addition, s)) {
                return true;
            }
        }
        return false;
    }

    /** The result of the three, or null. */
    public static ItemStack result(ItemStack template, ItemStack base, ItemStack addition) {
        // smithing_trim (item/ArmorTrims)
        if (template != null && base != null && addition != null && com.futureold.item.ArmorTrims.patternOf(template) != null) {
            return com.futureold.item.ArmorTrims.applyTrim(template, base, addition);
        }
        for (Recipe r : recipes()) {
            if (matches(r.template, template) && matches(r.base, base) && matches(r.addition, addition)) {
                ItemStack out = r.result.copy();
                out.stackSize = 1;
                out.setItemDamage(base.isItemStackDamageable() ? base.getItemDamage() : out.getItemDamage());
                if (base.hasTagCompound()) {
                    out.setTagCompound(
                        (net.minecraft.nbt.NBTTagCompound) base.getTagCompound()
                            .copy());
                }
                return out;
            }
        }
        return null;
    }
}
