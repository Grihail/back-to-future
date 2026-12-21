package com.futureold.entity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** Llama inventory container: body slot, chest columns and the player's inventory. */
public class ContainerLlama extends Container {

    private final EntityLlama llama;
    private final InventoryBasic mountInventory;
    private final int size;

    public ContainerLlama(InventoryPlayer playerInventory, EntityLlama llama) {
        this.llama = llama;
        this.mountInventory = llama.getInventory();
        this.size = this.mountInventory.getSizeInventory();
        this.mountInventory.openInventory();
        addSlotToContainer(new BodySlot(new BodyInventory(llama), 0, 8, 36));
        int columns = llama.getInventoryColumns();
        if (columns > 0 && this.size == columns * 3) {
            for (int y = 0; y < 3; y++) {
                for (int x = 0; x < columns; x++) {
                    addSlotToContainer(new Slot(this.mountInventory, x + y * columns, 80 + x * 18, 18 + y * 18));
                }
            }
        }
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 9; x++) {
                addSlotToContainer(new Slot(playerInventory, x + y * 9 + 9, 8 + x * 18, 84 + y * 18));
            }
        }
        for (int x = 0; x < 9; x++) {
            addSlotToContainer(new Slot(playerInventory, x, 8 + x * 18, 142));
        }
    }

    public EntityLlama getLlama() {
        return this.llama;
    }

    /** stillValid: the same inventory, the llama alive, within the player's reach of it and 4 more. */
    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (this.llama.hasInventoryChanged(this.mountInventory) || !this.llama.isEntityAlive()) {
            return false;
        }
        // Player.isWithinEntityInteractionRange(mount, 4): from its eyes to the box, 3 + 4
        double ex = player.posX;
        double ey = player.boundingBox.minY + 1.62D;
        double ez = player.posZ;
        double dx = Math.max(Math.max(this.llama.boundingBox.minX - ex, ex - this.llama.boundingBox.maxX), 0.0D);
        double dy = Math.max(Math.max(this.llama.boundingBox.minY - ey, ey - this.llama.boundingBox.maxY), 0.0D);
        double dz = Math.max(Math.max(this.llama.boundingBox.minZ - ez, ez - this.llama.boundingBox.maxZ), 0.0D);
        return dx * dx + dy * dy + dz * dz < 7.0D * 7.0D;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        this.mountInventory.closeInventory();
    }

    /** Shift-click: llama to player, player to the body slot or the chest. */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack clicked = null;
        Slot slot = (Slot) this.inventorySlots.get(index);
        if (slot != null && slot.getHasStack()) {
            ItemStack stack = slot.getStack();
            clicked = stack.copy();
            int playerStart = 1 + chestSlots();
            Slot body = getSlot(0);
            if (index < playerStart) {
                if (!mergeItemStack(stack, playerStart, this.inventorySlots.size(), true)) {
                    return null;
                }
            } else if (body.isItemValid(stack) && !body.getHasStack()) {
                if (!mergeItemStack(stack, 0, 1, false)) {
                    return null;
                }
            } else if (chestSlots() == 0 || !mergeItemStack(stack, 1, playerStart, false)) {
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
                } else if (!mergeItemStack(stack, playerEnd, playerEnd, false)) {
                    // (26.3's range: from the hotbar's start to the inventory's end, which are one)
                    return null;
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

    private int chestSlots() {
        return this.inventorySlots.size() - 1 - 36;
    }

    /** ArmorSlot of the body: a carpet, one at a time. */
    public static final class BodySlot extends Slot {

        BodySlot(IInventory inv, int index, int x, int y) {
            super(inv, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return EntityLlama.isCarpet(stack);
        }

        @Override
        public int getSlotStackLimit() {
            return 1;
        }
    }

    /** The llama's body slot as an inventory of one. */
    static final class BodyInventory implements IInventory {

        private final EntityLlama llama;

        BodyInventory(EntityLlama llama) {
            this.llama = llama;
        }

        @Override
        public int getSizeInventory() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return this.llama.getBodyItem();
        }

        @Override
        public ItemStack decrStackSize(int slot, int count) {
            ItemStack s = this.llama.getBodyItem();
            if (s == null) {
                return null;
            }
            ItemStack taken = s.copy();
            taken.stackSize = Math.min(count, s.stackSize);
            ItemStack left = s.copy();
            left.stackSize -= taken.stackSize;
            this.llama.setBodyItem(left.stackSize > 0 ? left : null);
            return taken;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            this.llama.setBodyItem(stack);
        }

        @Override
        public String getInventoryName() {
            return "futureold.llama.body";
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
            return this.llama.isEntityAlive();
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return EntityLlama.isCarpet(stack);
        }
    }
}
