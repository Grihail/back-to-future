package com.futureold.recipe;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

import com.futureold.item.ItemLingeringPotion;
import com.futureold.item.ModItems;

/** Tipped arrow recipe: eight arrows around a lingering potion. */
public class TippedArrowRecipe implements IRecipe {

    @Override
    public boolean matches(InventoryCrafting grid, World world) {
        if (grid.getSizeInventory() != 9) {
            return false;
        }
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                ItemStack s = grid.getStackInRowAndColumn(x, y);
                if (s == null) {
                    return false;
                }
                boolean ok = x == 1 && y == 1 ? s.getItem() instanceof ItemLingeringPotion : s.getItem() == Items.arrow;
                if (!ok) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting grid) {
        ItemStack source = grid.getStackInRowAndColumn(1, 1);
        ItemStack out = ModItems.stack("tipped_arrow", 8);
        if (out == null || source == null) {
            return null;
        }
        out.setItemDamage(source.getItemDamage());
        return out;
    }

    @Override
    public int getRecipeSize() {
        return 9;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return ModItems.stack("tipped_arrow", 8);
    }
}
