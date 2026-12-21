package com.futureold.entity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.futureold.item.ItemNautilusArmor;

/** Nautilus inventory: saddle and armor slots plus the player's inventory. */
public class ContainerNautilus extends Container {

    private final EntityModNautilus nautilus;

    public ContainerNautilus(InventoryPlayer playerInventory, EntityModNautilus nautilus) {
        this.nautilus = nautilus;
        addSlotToContainer(new EquipSlot(new Equipment(nautilus, true), 8, 18, true));
        addSlotToContainer(new EquipSlot(new Equipment(nautilus, false), 8, 36, false));
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 9; x++) {
                addSlotToContainer(new Slot(playerInventory, x + y * 9 + 9, 8 + x * 18, 84 + y * 18));
            }
        }
        for (int x = 0; x < 9; x++) {
            addSlotToContainer(new Slot(playerInventory, x, 8 + x * 18, 142));
        }
    }

    public EntityModNautilus getNautilus() {
        return this.nautilus;
    }

    /** stillValid: the nautilus alive, within the player's reach of it and 4 more. */
    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (!this.nautilus.isEntityAlive()) {
            return false;
        }
        double ex = player.posX;
        double ey = player.boundingBox.minY + 1.62D;
        double ez = player.posZ;
        double dx = Math.max(Math.max(this.nautilus.boundingBox.minX - ex, ex - this.nautilus.boundingBox.maxX), 0.0D);
        double dy = Math.max(Math.max(this.nautilus.boundingBox.minY - ey, ey - this.nautilus.boundingBox.maxY), 0.0D);
        double dz = Math.max(Math.max(this.nautilus.boundingBox.minZ - ez, ez - this.nautilus.boundingBox.maxZ), 0.0D);
        return dx * dx + dy * dy + dz * dz < 7.0D * 7.0D;
    }

    /** Shift-click: nautilus slots to the player, player items to the armor or saddle slot or across inventory. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack clicked = null;
        Slot slot = (Slot) this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            clicked = stack.copy();
            int playerStart = 2;
            Slot saddle = getSlot(0);
            Slot body = getSlot(1);
            if (index < playerStart) {
                if (!mergeItemStack(stack, playerStart, this.inventorySlots.size(), true)) {
                    return null;
                }
            } else if (body.isItemValid(stack) && !body.getHasStack()) {
                if (!mergeItemStack(stack, 1, 2, false)) {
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

    /** ArmorSlot: what the slot takes, one, while the nautilus can use it. */
    public static final class EquipSlot extends Slot {

        private final boolean saddle;
        private final EntityModNautilus nautilus;

        EquipSlot(Equipment inv, int x, int y, boolean saddle) {
            super(inv, 0, x, y);
            this.saddle = saddle;
            this.nautilus = inv.nautilus;
        }

        public boolean isSaddle() {
            return this.saddle;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return this.nautilus.canUseEquipmentSlots()
                && (this.saddle ? stack != null && stack.getItem() == Items.saddle : ItemNautilusArmor.is(stack));
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }

    /** The saddle or body slot as an inventory of one. */
    static final class Equipment implements IInventory {

        final EntityModNautilus nautilus;
        private final boolean saddle;

        Equipment(EntityModNautilus nautilus, boolean saddle) {
            this.nautilus = nautilus;
            this.saddle = saddle;
        }

        private ItemStack get() {
            return this.saddle ? this.nautilus.getSaddle() : this.nautilus.getBodyArmor();
        }

        private void set(ItemStack s) {
            if (this.saddle) {
                this.nautilus.setSaddle(s);
            } else {
                this.nautilus.setBodyArmor(s);
            }
        }

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return get();
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack s = get();
            if (s == null) {
                return null;
            }
            ItemStack taken = s.copy();
            taken.stackSize = Math.min(count, s.stackSize);
            ItemStack left = s.copy();
            left.stackSize -= taken.stackSize;
            set(left.stackSize > 0 ? left : null);
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            set(stack);
        }

        @Override
        public String getInventoryName() {
            return "futureold.nautilus." + (this.saddle ? "saddle" : "body");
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
            return this.nautilus.isEntityAlive();
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return this.saddle ? stack != null && stack.getItem() == Items.saddle : ItemNautilusArmor.is(stack);
        }
    }
}
