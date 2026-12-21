package com.futureold.trade;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Trade result slot: can only be taken when the payment covers the offer; taking it completes the trade. */
public final class SlotMerchantResult extends Slot {

    private final InventoryMerchant slots;
    private final EntityPlayer player;
    private final Merchant merchant;
    private int removeCount;

    public SlotMerchantResult(EntityPlayer player, Merchant merchant, InventoryMerchant slots, int id, int x, int y) {
        super(slots, id, x, y);
        this.player = player;
        this.merchant = merchant;
        this.slots = slots;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return false;
    }

    @Override
    public ItemStack decrStackSize(int amount) {
        if (getHasStack()) {
            this.removeCount += Math.min(amount, getStack().stackSize);
        }
        return super.decrStackSize(amount);
    }

    @Override
    protected void onCrafting(ItemStack picked, int count) {
        this.removeCount += count;
        onCrafting(picked);
    }

    @Override
    protected void onCrafting(ItemStack carried) {
        carried.onCrafting(this.player.worldObj, this.player, this.removeCount);
        this.removeCount = 0;
    }

    @Override
    public boolean canTakeStack(EntityPlayer player) {
        MerchantOffer offer = this.slots.getActiveOffer();
        if (offer == null) {
            return false;
        }
        ItemStack a = this.slots.getStackInSlot(0);
        ItemStack b = this.slots.getStackInSlot(1);
        return offer.satisfiedBy(a, b) || offer.satisfiedBy(b, a);
    }

    @Override
    public void onPickupFromSlot(EntityPlayer player, ItemStack carried) {
        onCrafting(carried);
        MerchantOffer offer = this.slots.getActiveOffer();
        if (offer != null) {
            ItemStack a = this.slots.getStackInSlot(0);
            ItemStack b = this.slots.getStackInSlot(1);
            if (offer.take(a, b) || offer.take(b, a)) {
                this.merchant.notifyTrade(offer);
                if (this.merchant instanceof net.minecraft.entity.Entity) {
                    com.futureold.advancement.Triggers
                        .villagerTrade(player, (net.minecraft.entity.Entity) this.merchant, carried);
                }
                TradeStats.traded(player);
                this.slots.setInventorySlotContents(0, a);
                this.slots.setInventorySlotContents(1, b);
            }
            this.merchant.overrideXp(this.merchant.getVillagerXp() + offer.getXp());
        }
    }
}
