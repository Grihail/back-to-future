package com.futureold.trade;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** An item and count a merchant wants; damage counts only where it is a kind (dyes, potions), not wear. */
public final class ItemCost {

    private final Item item;
    private final int damage;
    private final int count;

    public ItemCost(Item item, int damage, int count) {
        this.item = item;
        this.damage = damage;
        this.count = count;
    }

    /** The cost of a stack's item and count. */
    public static ItemCost of(ItemStack s) {
        return s == null ? null : new ItemCost(s.getItem(), s.getItemDamage(), s.stackSize);
    }

    public Item item() {
        return this.item;
    }

    public int count() {
        return this.count;
    }

    /** The item stack of the cost (a new one). */
    public ItemStack itemStack() {
        return new ItemStack(this.item, this.count, this.damage);
    }

    public boolean test(ItemStack s) {
        if (s == null || s.getItem() != this.item) {
            return false;
        }
        return !this.item.getHasSubtypes() || s.getItemDamage() == this.damage;
    }

    NBTTagCompound save() {
        return itemStack().writeToNBT(new NBTTagCompound());
    }

    static ItemCost load(NBTTagCompound t) {
        ItemStack s = ItemStack.loadItemStackFromNBT(t);
        return s == null ? null : of(s);
    }
}
