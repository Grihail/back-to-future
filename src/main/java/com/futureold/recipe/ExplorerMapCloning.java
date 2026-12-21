package com.futureold.recipe;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

import com.futureold.item.ItemExplorerMap;

/** Explorer map cloning: an explorer map plus empty maps make that many copies. */
public class ExplorerMapCloning implements IRecipe {

    @Override
    public boolean matches(InventoryCrafting grid, World world) {
        return getCraftingResult(grid) != null;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting grid) {
        ItemStack map = null;
        int empty = 0;
        for (int slot = 0; slot < grid.getSizeInventory(); slot++) {
            ItemStack stack = grid.getStackInSlot(slot);
            if (stack == null) {
                continue;
            }
            if (stack.getItem() instanceof ItemExplorerMap) {
                if (map != null) {
                    return null;
                }
                map = stack;
            } else if (stack.getItem() == Items.map) {
                empty++;
            } else {
                return null;
            }
        }
        if (map == null || empty < 1 || empty > 8) {
            return null;
        }
        ItemStack out = map.copy();
        out.stackSize = 1 + empty;
        return out;
    }

    @Override
    public int getRecipeSize() {
        return 9;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return null;
    }
}
