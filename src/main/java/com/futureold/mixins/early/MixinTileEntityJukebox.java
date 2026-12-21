package com.futureold.mixins.early;

import net.minecraft.block.BlockJukebox;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.Jukebox;

/** Jukebox tile as in 26.3: song time, ticking, hopper slot and playlist position. */
@Mixin(BlockJukebox.TileEntityJukebox.class)
public abstract class MixinTileEntityJukebox extends TileEntity implements Jukebox.State, IInventory {

    @Unique
    private long futureold$ticks = -1L;
    @Unique
    private int futureold$playlistPos = -1;

    @Shadow
    public abstract ItemStack func_145856_a();

    @Shadow
    public abstract void func_145857_a(ItemStack stack);

    @Override
    public long futureold$ticks() {
        return this.futureold$ticks;
    }

    @Override
    public void futureold$setTicks(long ticks) {
        this.futureold$ticks = ticks;
        markDirty();
    }

    @Override
    public int futureold$playlistPos() {
        return this.futureold$playlistPos;
    }

    @Override
    public void futureold$setPlaylistPos(int pos) {
        this.futureold$playlistPos = pos;
        markDirty();
    }

    @Override
    public void updateEntity() {
        if (this.worldObj != null) {
            Jukebox.tick(this.worldObj, this.xCoord, this.yCoord, this.zCoord, this, func_145856_a());
        }
    }

    /** The disc taken out (null): the song stops. */
    @Inject(method = "func_145857_a", at = @At("HEAD"))
    private void futureold$discOut(ItemStack stack, CallbackInfo ci) {
        if (stack == null && this.worldObj != null && !this.worldObj.isRemote) {
            Jukebox.stop(this.worldObj, this.xCoord, this.yCoord, this.zCoord, this);
        }
    }

    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void futureold$saveTicks(NBTTagCompound tag, CallbackInfo ci) {
        if (this.futureold$ticks >= 0L) {
            tag.setLong("ticks_since_song_started", this.futureold$ticks);
        }
        if (this.futureold$playlistPos >= 0) {
            tag.setInteger("playlist_position", this.futureold$playlistPos);
        }
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"))
    private void futureold$loadTicks(NBTTagCompound tag, CallbackInfo ci) {
        this.futureold$ticks = tag.hasKey("ticks_since_song_started") && func_145856_a() != null
            ? tag.getLong("ticks_since_song_started")
            : -1L;
        this.futureold$playlistPos = tag.hasKey("playlist_position") ? tag.getInteger("playlist_position") : -1;
    }

    // ContainerSingleItem, for hoppers

    @Override
    public int getSizeInventory() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 ? func_145856_a() : null;
    }

    /** Taken by a hopper: out, silent, the jukebox empty. */
    @Override
    public ItemStack decrStackSize(int slot, int count) {
        ItemStack disc = func_145856_a();
        if (slot != 0 || disc == null || count <= 0) {
            return null;
        }
        this.worldObj.playAuxSFX(1005, this.xCoord, this.yCoord, this.zCoord, 0);
        this.worldObj.playRecord(null, this.xCoord, this.yCoord, this.zCoord);
        func_145857_a(null);
        this.worldObj.setBlockMetadataWithNotify(this.xCoord, this.yCoord, this.zCoord, 0, 2);
        return disc;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return null;
    }

    /** Put in by a hopper: it plays. */
    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (slot != 0) {
            return;
        }
        if (stack == null) {
            decrStackSize(0, 1);
        } else if (func_145856_a() == null) {
            Jukebox.insert(this.worldObj, this.xCoord, this.yCoord, this.zCoord, stack);
        }
    }

    @Override
    public String getInventoryName() {
        return "container.jukebox";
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
    public boolean isUseableByPlayer(EntityPlayer player) {
        return false;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    /** canPlaceItem: a disc, into an empty jukebox. */
    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return slot == 0 && stack != null && stack.getItem() instanceof ItemRecord && func_145856_a() == null
            && this.worldObj.getBlock(this.xCoord, this.yCoord, this.zCoord) == Blocks.jukebox;
    }
}
