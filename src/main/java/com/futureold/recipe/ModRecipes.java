package com.futureold.recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.RecipeSorter;
import net.minecraftforge.oredict.RecipeSorter.Category;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import com.futureold.FutureOld;
import com.futureold.content.Refs;
import com.futureold.content.Spec;

import cpw.mods.fml.common.registry.GameRegistry;

/** Recipes from recipes.json; ingredients are items or ore dictionary names. */
public final class ModRecipes {

    private ModRecipes() {}

    /** Call in init, when all items exist. */
    public static void register() {
        Spec.RecipeSpec spec = Spec.recipes();
        for (Map.Entry<String, List<String>> e : spec.ore.entrySet()) {
            for (String ref : e.getValue()) {
                ItemStack stack = Refs.stack(ref, 1);
                if (stack != null) {
                    OreDictionary.registerOre(e.getKey(), stack);
                }
            }
        }
        for (Spec.Shaped r : spec.shaped) {
            if (r.replaces) {
                removeVanilla(Refs.stack(r.result, 1));
            }
        }
        for (Spec.Shapeless r : spec.shapeless) {
            if (r.replaces) {
                removeVanilla(Refs.stack(r.result, 1));
            }
        }
        int skipped = 0;
        for (Spec.Shaped r : spec.shaped) {
            ItemStack out = Refs.stack(r.result, r.count);
            List<Object> args = new ArrayList<>(r.pattern);
            boolean ok = out != null;
            for (Map.Entry<String, String> k : r.key.entrySet()) {
                Object ing = ingredient(k.getValue());
                ok &= ing != null;
                args.add(
                    k.getKey()
                        .charAt(0));
                args.add(ing);
            }
            if (ok) {
                GameRegistry.addRecipe(new ShapedOreRecipe(out, args.toArray()));
            } else {
                skipped++;
            }
        }
        for (Spec.Shapeless r : spec.shapeless) {
            ItemStack out = Refs.stack(r.result, r.count);
            if (out != null && r.effects != null) {
                com.futureold.item.ItemSuspiciousStew.setEffects(out, r.effects);
            }
            List<Object> args = new ArrayList<>();
            boolean ok = out != null;
            for (String i : r.ingredients) {
                Object ing = ingredient(i);
                ok &= ing != null;
                args.add(ing);
            }
            if (ok) {
                GameRegistry.addRecipe(new ShapelessOreRecipe(out, args.toArray()));
            } else {
                skipped++;
            }
        }
        RecipeSorter.register(
            FutureOld.MOD_ID + ":shield_decoration",
            ShieldDecorationRecipe.class,
            Category.SHAPELESS,
            "after:minecraft:shapeless");
        GameRegistry.addRecipe(new ShieldDecorationRecipe());
        RecipeSorter.register(
            FutureOld.MOD_ID + ":decorated_pot",
            DecoratedPotRecipe.class,
            Category.SHAPED,
            "after:minecraft:shaped");
        GameRegistry.addRecipe(new DecoratedPotRecipe());
        RecipeSorter.register(
            FutureOld.MOD_ID + ":tipped_arrow",
            TippedArrowRecipe.class,
            Category.SHAPED,
            "after:minecraft:shaped");
        GameRegistry.addRecipe(new TippedArrowRecipe());
        RecipeSorter.register(
            FutureOld.MOD_ID + ":explorer_map_cloning",
            ExplorerMapCloning.class,
            Category.SHAPELESS,
            "after:minecraft:shapeless");
        GameRegistry.addRecipe(new ExplorerMapCloning());
        RecipeSorter.register(
            FutureOld.MOD_ID + ":transmute",
            TransmuteRecipe.class,
            Category.SHAPELESS,
            "after:minecraft:shapeless");
        for (Spec.Transmute r : spec.transmute) {
            ItemStack out = Refs.stack(r.result, 1);
            Object input = ingredient(r.input);
            Object material = ingredient(r.material);
            if (out != null && input != null && material != null) {
                GameRegistry.addRecipe(new TransmuteRecipe(input, material, out));
            } else {
                skipped++;
            }
        }
        for (Spec.Smelting r : spec.smelting) {
            ItemStack in = Refs.stack(r.input, 1);
            ItemStack out = Refs.stack(r.result, r.count);
            if (in != null && out != null) {
                GameRegistry.addSmelting(in, out, r.xp);
            } else {
                skipped++;
            }
        }
        if (skipped > 0) {
            FutureOld.LOGGER.warn("{} recipes name items the game does not have", skipped);
        }
    }

    /** Removes vanilla recipes replaced by recipes.json ones (cake and pumpkin pie from any egg). */
    @SuppressWarnings("unchecked")
    private static void removeVanilla(ItemStack result) {
        if (result == null) {
            return;
        }
        for (java.util.Iterator<IRecipe> it = CraftingManager.getInstance()
            .getRecipeList()
            .iterator(); it.hasNext();) {
            IRecipe r = it.next();
            ItemStack out = r.getRecipeOutput();
            if ((r.getClass() == ShapedRecipes.class || r.getClass() == ShapelessRecipes.class) && out != null
                && out.getItem() == result.getItem()
                && out.getItemDamage() == result.getItemDamage()) {
                it.remove();
            }
        }
    }

    private static Object ingredient(String ref) {
        return ref.startsWith("ore:") ? ref.substring(4) : Refs.stack(ref, 1);
    }

}
