package com.futureold.compat.nei;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.futureold.content.Refs;
import com.futureold.entity.PiglinAi;
import com.futureold.item.ModItems;
import com.futureold.item.SoulSpeed;

import codechicken.nei.NEIServerUtils;
import codechicken.nei.recipe.GuiRecipe;

/** NEI piglin bartering: a gold ingot and everything a piglin may throw back, with chances. */
public class BarteringHandler extends OneToOneHandler {

    static final String ID = "futureold.bartering";
    private static final DecimalFormat PERCENT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance());

    /** Each entry's result as shown, its tooltip lines alike. */
    private static List<ItemStack[]> recipes;
    private static List<List<String>> tips;

    private static synchronized void build() {
        if (recipes != null) {
            return;
        }
        recipes = new ArrayList<>();
        tips = new ArrayList<>();
        int total = 0;
        for (PiglinAi.Barter b : PiglinAi.data().bartering) {
            if (Refs.stack(b.item, 1) != null) {
                total += b.weight;
            }
        }
        for (PiglinAi.Barter b : PiglinAi.data().bartering) {
            ItemStack s = Refs.stack(b.item, b.min);
            if (s == null) {
                continue;
            }
            List<String> t = new ArrayList<>();
            if ("soul_speed".equals(b.function) && SoulSpeed.SOUL_SPEED != null) {
                if (s.getItem() == Items.book) {
                    s = new ItemStack(Items.enchanted_book);
                    Items.enchanted_book.addEnchantment(s, new EnchantmentData(SoulSpeed.SOUL_SPEED, 1));
                } else {
                    s.addEnchantment(SoulSpeed.SOUL_SPEED, 1);
                }
                t.add(EnumChatFormatting.YELLOW + StatCollector.translateToLocal("futureold.nei.bartering.enchanted"));
            }
            t.add(
                StatCollector.translateToLocalFormatted(
                    "futureold.nei.chance",
                    PERCENT.format(100.0D * b.weight / total) + "%"));
            t.add(
                StatCollector
                    .translateToLocalFormatted("futureold.nei.count", b.min == b.max ? "" + b.min : b.min + "-" + b.max));
            recipes.add(new ItemStack[] { new ItemStack(Items.gold_ingot), s });
            tips.add(t);
        }
    }

    @Override
    String id() {
        return ID;
    }

    @Override
    List<ItemStack[]> recipes() {
        build();
        return recipes;
    }

    @Override
    ItemStack station() {
        return ModItems.stack("piglin_spawn_egg", 1);
    }

    @Override
    public String getRecipeName() {
        return StatCollector.translateToLocal("futureold.nei.bartering");
    }

    /** The result's chance and count under its name. */
    @Override
    public List<String> handleItemTooltip(GuiRecipe<?> gui, ItemStack stack, List<String> currenttip, int recipe) {
        currenttip = super.handleItemTooltip(gui, stack, currenttip, recipe);
        if (stack == null || recipe >= this.arecipes.size()) {
            return currenttip;
        }
        Pair p = (Pair) this.arecipes.get(recipe);
        if (!NEIServerUtils.areStacksSameTypeCrafting(p.out.item, stack)) {
            return currenttip;
        }
        build();
        for (int i = 0; i < recipes.size(); i++) {
            if (ItemStack.areItemStacksEqual(recipes.get(i)[1], p.out.item)) {
                currenttip.addAll(tips.get(i));
                break;
            }
        }
        return currenttip;
    }
}
