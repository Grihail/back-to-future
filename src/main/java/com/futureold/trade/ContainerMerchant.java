package com.futureold.trade;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Merchant menu with 26.3 slot positions; picking an offer moves its payment into the slots. */
public final class ContainerMerchant extends Container {

    private final Merchant trader;
    private final InventoryMerchant tradeContainer;
    private int merchantLevel;
    private boolean showProgressBar;
    private boolean canRestock;

    public ContainerMerchant(InventoryPlayer inventory, Merchant merchant) {
        this.trader = merchant;
        this.tradeContainer = new InventoryMerchant(merchant);
        addSlotToContainer(new Slot(this.tradeContainer, 0, 136, 37));
        addSlotToContainer(new Slot(this.tradeContainer, 1, 162, 37));
        addSlotToContainer(new SlotMerchantResult(inventory.player, merchant, this.tradeContainer, 2, 220, 37));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(inventory, col + row * 9 + 9, 108 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(inventory, col, 108 + col * 18, 142));
        }
    }

    public Merchant merchant() {
        return this.trader;
    }

    public void setShowProgressBar(boolean show) {
        this.showProgressBar = show;
    }

    public boolean showProgressBar() {
        return this.showProgressBar;
    }

    @Override
    public void onCraftMatrixChanged(IInventory inventory) {
        this.tradeContainer.updateSellItem();
        super.onCraftMatrixChanged(inventory);
    }

    public void updateSellItem() {
        this.tradeContainer.updateSellItem();
    }

    public void setSelectionHint(int hint) {
        this.tradeContainer.setSelectionHint(hint);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return this.trader.stillValid(player);
    }

    public int getTraderXp() {
        return this.trader.getVillagerXp();
    }

    public int getFutureTraderXp() {
        return this.tradeContainer.getFutureXp();
    }

    public void setXp(int xp) {
        this.trader.overrideXp(xp);
    }

    public int getTraderLevel() {
        return this.merchantLevel;
    }

    public void setMerchantLevel(int level) {
        this.merchantLevel = level;
    }

    public void setCanRestock(boolean canRestock) {
        this.canRestock = canRestock;
    }

    public boolean canRestock() {
        return this.canRestock;
    }

    @Override
    public boolean func_94530_a(ItemStack carried, Slot target) {
        // canTakeItemForPickAll
        return false;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack clicked = null;
        Slot slot = (Slot) this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            clicked = stack.copy();
            if (index == 2) {
                if (!mergeItemStack(stack, 3, 39, true)) {
                    return null;
                }
                slot.onSlotChange(stack, clicked);
                playTradeSound();
            } else if (index != 0 && index != 1) {
                if (index >= 3 && index < 30) {
                    if (!mergeItemStack(stack, 30, 39, false)) {
                        return null;
                    }
                } else if (index >= 30 && index < 39 && !mergeItemStack(stack, 3, 30, false)) {
                    return null;
                }
            } else if (!mergeItemStack(stack, 3, 39, false)) {
                return null;
            }
            if (stack.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
            if (stack.stackSize == clicked.stackSize) {
                return null;
            }
            slot.onPickupFromSlot(player, stack);
        }
        return clicked;
    }

    private void playTradeSound() {
        if (!this.trader.isClientSide() && this.trader instanceof Entity) {
            Entity e = (Entity) this.trader;
            e.worldObj.playSoundEffect(e.posX, e.posY, e.posZ, this.trader.getNotifyTradeSound(), 1.0F, 1.0F);
        }
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        this.trader.setTradingPlayer(null);
        if (!this.trader.isClientSide()) {
            for (int i = 0; i < 2; i++) {
                ItemStack s = this.tradeContainer.getStackInSlotOnClosing(i);
                if (s == null) {
                    continue;
                }
                if (!player.isEntityAlive() || player instanceof EntityPlayerMP
                    && ((EntityPlayerMP) player).playerNetServerHandler == null) {
                    player.dropPlayerItemWithRandomChoice(s, false);
                } else if (!player.inventory.addItemStackToInventory(s)) {
                    player.dropPlayerItemWithRandomChoice(s, false);
                }
            }
        }
    }

    /** tryMoveItems: the payment of the selected offer, from the inventory, after putting back what was there. */
    public void tryMoveItems(int newTradeIndex) {
        if (newTradeIndex < 0 || getOffers().size() <= newTradeIndex) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            ItemStack old = this.tradeContainer.getStackInSlot(i);
            if (old != null) {
                if (!mergeItemStack(old, 3, 39, true)) {
                    return;
                }
                this.tradeContainer.setInventorySlotContents(i, old.stackSize > 0 ? old : null);
            }
        }
        if (this.tradeContainer.getStackInSlot(0) == null && this.tradeContainer.getStackInSlot(1) == null) {
            MerchantOffer offer = getOffers().get(newTradeIndex);
            moveFromInventoryToPaymentSlot(0, offer.getItemCostA());
            if (offer.getItemCostB() != null) {
                moveFromInventoryToPaymentSlot(1, offer.getItemCostB());
            }
        }
    }

    private void moveFromInventoryToPaymentSlot(int paymentSlot, ItemCost cost) {
        for (int i = 3; i < 39; i++) {
            Slot slot = (Slot) this.inventorySlots.get(i);
            ItemStack item = slot.getStack();
            if (item != null && cost.test(item)) {
                ItemStack current = this.tradeContainer.getStackInSlot(paymentSlot);
                if (current == null || current.isItemEqual(item) && ItemStack.areItemStackTagsEqual(current, item)) {
                    int max = item.getMaxStackSize();
                    int have = current == null ? 0 : current.stackSize;
                    int move = Math.min(max - have, item.stackSize);
                    ItemStack payment = item.copy();
                    payment.stackSize = have + move;
                    item.stackSize -= move;
                    if (item.stackSize <= 0) {
                        slot.putStack(null);
                    }
                    this.tradeContainer.setInventorySlotContents(paymentSlot, payment);
                    if (payment.stackSize >= max) {
                        break;
                    }
                }
            }
        }
    }

    public void setOffers(MerchantOffers offers) {
        this.trader.overrideOffers(offers);
    }

    public MerchantOffers getOffers() {
        return this.trader.getOffers();
    }
}
