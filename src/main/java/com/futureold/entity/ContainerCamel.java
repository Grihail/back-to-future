package com.futureold.entity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Camel inventory: a saddle slot and the player's inventory, no chest or body slot. */
public class ContainerCamel extends Container {

    private final EntityCamel camel;

    public ContainerCamel(InventoryPlayer playerInventory, EntityCamel camel) {
        this.camel = camel;
        addSlotToContainer(new SaddleSlot(new SaddleInventory(camel), 8, 18));
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 9; x++) {
                addSlotToContainer(new Slot(playerInventory, x + y * 9 + 9, 8 + x * 18, 84 + y * 18));
            }
        }
        for (int x = 0; x < 9; x++) {
            addSlotToContainer(new Slot(playerInventory, x, 8 + x * 18, 142));
        }
    }

    public EntityCamel getCamel() {
        return this.camel;
    }

    /** stillValid: the camel alive, within the player's reach of it and 4 more. */
    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (!this.camel.isEntityAlive()) {
            return false;
        }
        double ex = player.posX;
        double ey = player.boundingBox.minY + 1.62D;
        double ez = player.posZ;
        double dx = Math.max(Math.max(this.camel.boundingBox.minX - ex, ex - this.camel.boundingBox.maxX), 0.0D);
        double dy = Math.max(Math.max(this.camel.boundingBox.minY - ey, ey - this.camel.boundingBox.maxY), 0.0D);
        double dz = Math.max(Math.max(this.camel.boundingBox.minZ - ez, ez - this.camel.boundingBox.maxZ), 0.0D);
        return dx * dx + dy * dy + dz * dz < 7.0D * 7.0D;
    }

    /** Shift-click: the saddle to the player, the player's saddle into the slot, else inventory and hotbar. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack clicked = null;
        Slot slot = (Slot) this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            clicked = stack.copy();
            int playerStart = 1;
            Slot saddle = getSlot(0);
            if (index < playerStart) {
                if (!mergeItemStack(stack, playerStart, this.inventorySlots.size(), true)) {
                    return null;
                }
            } else if (saddle.isItemValid(stack) && !saddle.getHasStack()) {
                if (!mergeItemStack(stack, 0, 1, false)) {
                    return null;
                }
            } else {
                int playerEnd = playerStart + 27;
                int hotbarEnd = playerEnd + 9;
                if (index >= playerEnd && index < hotbarEnd) {
                    if (!mergeItemStack(stack, playerStart, playerEnd, false)) {
                        return null;
                    }
                } else if (index >= playerStart && index < playerEnd) {
                    if (!mergeItemStack(stack, playerEnd, hotbarEnd, false)) {
                        return null;
                    }
                }
                return null;
            }
            if (stack.stackSize == 0) {
                slot.putStack(null);
            } else {
                slot.onSlotChanged();
            }
        }
        return clicked;
    }

    /** The saddle slot: a saddle, one, while the camel can use it. */
    public static final class SaddleSlot extends Slot {

        private final EntityCamel camel;

        SaddleSlot(SaddleInventory inv, int x, int y) {
            super(inv, 0, x, y);
            this.camel = inv.camel;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return this.camel.canUseSaddleSlot() && stack != null && stack.getItem() == Items.saddle;
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }

    /** The saddle slot as an inventory of one. */
    static final class SaddleInventory implements IInventory {

        final EntityCamel camel;

        SaddleInventory(EntityCamel camel) {
            this.camel = camel;
        }

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return this.camel.getSaddle();
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack s = this.camel.getSaddle();
            if (s == null) {
                return null;
            }
            ItemStack taken = s.copy();
            taken.stackSize = Math.min(count, s.stackSize);
            ItemStack left = s.copy();
            left.stackSize -= taken.stackSize;
            this.camel.setSaddle(left.stackSize > 0 ? left : null);
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            this.camel.setSaddle(stack);
        }

        @Override
        public String getInventoryName() {
            return "futureold.camel.saddle";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 1;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return this.camel.isEntityAlive();
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return stack != null && stack.getItem() == Items.saddle;
        }
    }
}
