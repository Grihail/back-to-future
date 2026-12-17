package com.futureold.item;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.item.ItemStack;

import com.futureold.FixedIds;
import com.futureold.FutureOld;

/**
 * 26.3's Lunge (enchantment/lunge.json): spears only, levels 1 to 3, weight 5, costs 5 + 8 per level above the first
 * up to 25 + 8 per level. What it does after a jab is entity/Spears.lunge. Its id (FixedIds) is the first free one from
 * {@link #ID} (1.7.10's enchantments are numbered).
 */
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
