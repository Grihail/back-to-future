package com.futureold.block;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

/** 27-slot container tile saved like vanilla chests, with open count and deferred loot table. */
public abstract class TileInventory extends TileEntity implements IInventory, LootContainers.Holder {

    protected ItemStack[] items = new ItemStack[27];
    /** Players looking inside now (server; the clients learn it from the block event). */
    public int viewers;
    /** The loot table not rolled yet (26.3's id), and its seed: {@link LootContainers}. */
    private String lootTable;
    private long lootSeed;

    @Override
    public String futureold$lootTable() {
        return this.lootTable;
    }

    @Override
    public void futureold$setLootTable(String table) {
        this.lootTable = table;
    }

    @Override
    public long futureold$lootSeed() {
        return this.lootSeed;
    }

    @Override
    public void futureold$setLootSeed(long seed) {
        this.lootSeed = seed;
    }

    /** unpackLootTable(null) before a slot is read or changed, as 26.3's getItem, removeItem, setItem, isEmpty. */
    private void unpack() {
        if (this.lootTable != null) {
            LootContainers.unpack(this, null);
        }
    }

    /** The name the GUI shows (the block's). */
    protected abstract String name();

    @Override
    public int getSizeInventory() {
        return this.items.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        unpack();
        return this.items[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        unpack();
        ItemStack s = this.items[slot];
        if (s == null) {
            return null;
        }
        if (s.stackSize <= count) {
            this.items[slot] = null;
            markDirty();
            return s;
        }
        ItemStack out = s.splitStack(count);
        markDirty();
        return out;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        unpack();
        ItemStack s = this.items[slot];
        this.items[slot] = null;
        return s;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        unpack();
        this.items[slot] = stack;
        if (stack != null && stack.stackSize > getInventoryStackLimit()) {
            stack.stackSize = getInventoryStackLimit();
        }
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return name();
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
    public boolean isUseableByPlayer(EntityPlayer player) {
        return this.worldObj.getTileEntity(this.xCoord, this.yCoord, this.zCoord) == this
            && player.getDistanceSq(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {
        if (this.viewers < 0) {
            this.viewers = 0;
        }
        this.viewers++;
        changedViewers(true);
    }

    @Override
    public void closeInventory() {
        this.viewers--;
        changedViewers(false);
    }

    /** The count of players changed: tell the clients (event 1), and let the block react (open, sounds). */
    protected void changedViewers(boolean opened) {
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.worldObj.addBlockEvent(this.xCoord, this.yCoord, this.zCoord, getBlockType(), 1, this.viewers);
        }
    }

    @Override
    public boolean receiveClientEvent(int id, int param) {
        if (id == 1) {
            this.viewers = param;
            return true;
        }
        return super.receiveClientEvent(id, param);
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }

    public void writeItems(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < this.items.length; i++) {
            if (this.items[i] != null) {
                NBTTagCompound t = new NBTTagCompound();
                t.setByte("Slot", (byte) i);
                this.items[i].writeToNBT(t);
                list.appendTag(t);
            }
        }
        tag.setTag("Items", list);
    }

    public void readItems(NBTTagCompound tag) {
        this.items = new ItemStack[27];
        NBTTagList list = tag.getTagList("Items", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            int slot = t.getByte("Slot") & 255;
            if (slot < this.items.length) {
                this.items[slot] = ItemStack.loadItemStackFromNBT(t);
            }
        }
    }

    public boolean isEmpty() {
        unpack();
        for (ItemStack s : this.items) {
            if (s != null) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writeItems(tag);
        LootContainers.write(this, tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readItems(tag);
        LootContainers.read(this, tag);
    }

}
