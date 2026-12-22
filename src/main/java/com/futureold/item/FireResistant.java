package com.futureold.item;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import com.futureold.block.ModBlocks;

/** Fire-resistant items: don't burn as items, float in lava, and fire doesn't wear them as armor. */
public final class FireResistant {

    /** Items.java's fireResistant() ones the mod has. */
    private static final String[] IDS = { "ancient_debris", "netherite_block", "netherite_ingot", "netherite_scrap",
        "netherite_sword", "netherite_shovel", "netherite_pickaxe", "netherite_axe", "netherite_hoe",
        "netherite_helmet", "netherite_chestplate", "netherite_leggings", "netherite_boots", "netherite_horse_armor",
        "netherite_spear", "netherite_nautilus_armor" };
    /** Item id << 16 | damage. */
    private static Set<Long> keys;

    private FireResistant() {}

    private static long key(Item item, int damage) {
        return (long) Item.getIdFromItem(item) << 16 | damage & 0xFFFF;
    }

    public static boolean is(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        if (keys == null) {
            Set<Long> k = new HashSet<>();
            for (String id : IDS) {
                ItemStack s = ModItems.stack(id, 1);
                if (s != null) {
                    k.add(key(s.getItem(), s.getItemDamage()));
                }
                Block b = ModBlocks.get(id);
                if (b != null && Item.getItemFromBlock(b) != null) {
                    k.add(key(Item.getItemFromBlock(b), ModBlocks.metaOf(id)));
                }
            }
            keys = k;
        }
        return keys.contains(key(stack.getItem(), stack.getItemDamage()));
    }

    /** ItemStack.canBeHurtBy: not by fire. */
    public static boolean hurtBy(ItemStack stack, DamageSource source) {
        return !source.isFireDamage() || !is(stack);
    }
}
