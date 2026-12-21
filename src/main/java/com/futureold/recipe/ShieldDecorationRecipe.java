package com.futureold.recipe;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;

import com.futureold.block.BannerPatterns;
import com.futureold.block.BlockBanner;
import com.futureold.item.ItemShield;

/** Shield decoration: a banner and an undecorated shield give the shield with the banner's pattern. */
public class ShieldDecorationRecipe implements IRecipe {

    /** The banner and the shield of the grid, or null if it is not this recipe. */
    private static ItemStack[] parts(InventoryCrafting grid) {
        ItemStack banner = null, shield = null;
        for (int slot = 0; slot < grid.getSizeInventory(); slot++) {
            ItemStack stack = grid.getStackInSlot(slot);
            if (stack == null) {
                continue;
            }
            if (stack.getItem() instanceof BlockBanner.ItemBanner) {
                if (banner != null) {
                    return null;
                }
                banner = stack;
            } else if (stack.getItem() instanceof ItemShield && BannerPatterns.of(stack)
                .isEmpty()) {
                    if (shield != null) {
                        return null;
                    }
                    shield = stack;
                } else {
                    return null;
                }
        }
        return banner == null || shield == null ? null : new ItemStack[] { banner, shield };
    }

    @Override
    public boolean matches(InventoryCrafting grid, World world) {
        return parts(grid) != null;
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting grid) {
        ItemStack[] parts = parts(grid);
        if (parts == null) {
            return null;
        }
        ItemStack out = parts[1].copy();
        out.stackSize = 1;
        ItemShield
            .decorate(out, ((BlockBanner.ItemBanner) parts[0].getItem()).colorIndex(), BannerPatterns.of(parts[0]));
        return out;
    }

    @Override
    public int getRecipeSize() {
        return 2;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return null;
    }
}
