package com.futureold.item;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.item.ItemStack;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

/** Lunge enchantment for spears, levels 1-3; the effect itself is in Spears.lunge. */
public class EnchantmentLunge extends Enchantment {

    public static Enchantment LUNGE;

    private EnchantmentLunge(int id) {
        super(id, 5, EnumEnchantmentType.weapon);
        setName(FutureOld.MOD_ID + ".lunge");
    }

    /** Call in pre-init (before a world's enchanted items are read). */
    public static void register() {
        int id = FixedIds.enchantment("lunge");
        if (id >= 0) {
            LUNGE = new EnchantmentLunge(id);
        }
    }

    @Override
    public int getMaxLevel() {
        return 3;
    }

    @Override
    public int getMinEnchantability(int level) {
        return 5 + (level - 1) * 8;
    }

    @Override
    public int getMaxEnchantability(int level) {
        return 25 + (level - 1) * 8;
    }

    @Override
    public boolean canApply(ItemStack stack) {
        return stack.getItem() instanceof ItemSpear;
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        return canApply(stack);
    }
}
