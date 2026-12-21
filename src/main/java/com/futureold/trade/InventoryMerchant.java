package com.futureold.trade;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

/** Merchant slots: two payments and the result of the offer they buy. */
public final class InventoryMerchant implements IInventory {

    private final Merchant merchant;
    private final ItemStack[] items = new ItemStack[3];
    private MerchantOffer activeOffer;
    private int selectionHint;
    private int futureXp;

    public InventoryMerchant(Merchant merchant) {
        this.merchant = merchant;
    }

    @Override
    public int getSizeInventory() {
        return 3;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return this.items[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack s = this.items[slot];
        if (s == null) {
            return null;
        }
        if (slot == 2) {
            this.items[slot] = null;
            return s;
        }
        ItemStack result;
        if (s.stackSize <= count) {
            result = s;
            this.items[slot] = null;
        } else {
            result = s.splitStack(count);
        }
        updateSellItem();
        return result;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        ItemStack s = this.items[slot];
        this.items[slot] = null;
        return s;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (stack != null && stack.stackSize <= 0) {
            stack = null;
        }
        this.items[slot] = stack;
        if (stack != null && stack.stackSize > getInventoryStackLimit()) {
            stack.stackSize = getInventoryStackLimit();
        }
        if (slot == 0 || slot == 1) {
            updateSellItem();
        }
    }

    @Override
    public String getInventoryName() {
        return "mob.villager";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public void markDirty() {
        updateSellItem();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return this.merchant.getTradingPlayer() == player;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }

    /** updateSellItem. */
    public void updateSellItem() {
        this.activeOffer = null;
        ItemStack buyA;
        ItemStack buyB;
        if (this.items[0] == null) {
            buyA = this.items[1];
            buyB = null;
        } else {
            buyA = this.items[0];
            buyB = this.items[1];
        }
        if (buyA == null) {
            this.items[2] = null;
            this.futureXp = 0;
            return;
        }
        MerchantOffers offers = this.merchant.getOffers();
        if (!offers.isEmpty()) {
            MerchantOffer offer = offers.getRecipeFor(buyA, buyB, this.selectionHint);
            if (offer == null || offer.isOutOfStock()) {
                this.activeOffer = offer;
                offer = offers.getRecipeFor(buyB, buyA, this.selectionHint);
            }
            if (offer != null && !offer.isOutOfStock()) {
                this.activeOffer = offer;
                this.items[2] = offer.assemble();
                this.futureXp = offer.getXp();
            } else {
                this.items[2] = null;
                this.futureXp = 0;
            }
        }
        this.merchant.notifyTradeUpdated(this.items[2]);
    }

    public MerchantOffer getActiveOffer() {
        return this.activeOffer;
    }

    public void setSelectionHint(int hint) {
        this.selectionHint = hint;
        updateSellItem();
    }

    public int getFutureXp() {
        return this.futureXp;
    }
}
