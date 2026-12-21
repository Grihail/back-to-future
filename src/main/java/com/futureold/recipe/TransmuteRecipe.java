package com.futureold.recipe;

import java.util.List;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

/** One input plus one material gives the result with the input's data, like dyeing a shulker box. */
public class TransmuteRecipe implements IRecipe {

    /** An item (any damage if the wildcard) or an ore dictionary name. */
    private final Object input;
    private final Object material;
    private final ItemStack result;

    public TransmuteRecipe(Object input, Object material, ItemStack result) {
        this.input = input;
        this.material = material;
        this.result = result;
    }

    @Override
    public boolean matches(InventoryCrafting grid, World world) {
        ItemStack found = null;
        int materials = 0;
        for (int slot = 0; slot < grid.getSizeInventory(); slot++) {
            ItemStack stack = grid.getStackInSlot(slot);
            if (stack == null) {
                continue;
            }
            if (test(this.input, stack)) {
                if (found != null) {
                    return false;
                }
                found = stack;
            } else if (test(this.material, stack)) {
                if (++materials > 1) {
                    return false;
                }
            } else {
                return false;
            }
        }
        if (found == null || materials != 1) {
            return false;
        }
        // isSameItemSameComponents(input, result): nothing would change
        ItemStack out = assemble(found);
        return !(out.getItem() == found.getItem() && out.getItemDamage() == found.getItemDamage()
            && ItemStack.areItemStackTagsEqual(out, found));
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting grid) {
        for (int slot = 0; slot < grid.getSizeInventory(); slot++) {
            ItemStack stack = grid.getStackInSlot(slot);
            if (stack != null && test(this.input, stack)) {
                return assemble(stack);
            }
        }
        return null;
    }

    /** createWithOriginalComponents: the result with the input's data. */
    private ItemStack assemble(ItemStack in) {
        ItemStack out = this.result.copy();
        out.stackSize = 1;
        if (in.hasTagCompound()) {
            out.setTagCompound(
                (net.minecraft.nbt.NBTTagCompound) in.getTagCompound()
                    .copy());
        }
        return out;
    }

    private static boolean test(Object ingredient, ItemStack stack) {
        if (ingredient instanceof ItemStack) {
            return OreDictionary.itemMatches((ItemStack) ingredient, stack, false);
        }
        List<ItemStack> ores = OreDictionary.getOres((String) ingredient);
        for (ItemStack ore : ores) {
            if (OreDictionary.itemMatches(ore, stack, false)) {
                return true;
            }
        }
        return false;
    }

    /** The item changed and what changes it: items or ore dictionary names (recipe viewers). */
    public Object input() {
        return this.input;
    }

    public Object material() {
        return this.material;
    }

    @Override
    public int getRecipeSize() {
        return 2;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return this.result;
    }
}
