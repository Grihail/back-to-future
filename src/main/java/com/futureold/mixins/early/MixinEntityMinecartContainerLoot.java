package com.futureold.mixins.early;

import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.item.EntityMinecartContainer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.LootContainers;

/** Chest and hopper minecarts keep their loot table and seed until first opened or read. */
@Mixin(EntityMinecartContainer.class)
public abstract class MixinEntityMinecartContainerLoot extends EntityMinecart implements LootContainers.Holder {

    @Unique
    private String futureold$lootTable;
    @Unique
    private long futureold$lootSeed;

    private MixinEntityMinecartContainerLoot(World world) {
        super(world);
    }

    @Override
    public String futureold$lootTable() {
        return this.futureold$lootTable;
    }

    @Override
    public void futureold$setLootTable(String table) {
        this.futureold$lootTable = table;
    }

    @Override
    public long futureold$lootSeed() {
        return this.futureold$lootSeed;
    }

    @Override
    public void futureold$setLootSeed(long seed) {
        this.futureold$lootSeed = seed;
    }

    @Unique
    private int futureold$unpack(int slot) {
        if (this.futureold$lootTable != null) {
            LootContainers.unpack(this, null);
        }
        return slot;
    }

    @ModifyVariable(method = "getStackInSlot", at = @At("HEAD"), argsOnly = true)
    private int futureold$unpackOnGet(int slot) {
        return futureold$unpack(slot);
    }

    @ModifyVariable(method = "decrStackSize", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int futureold$unpackOnRemove(int slot) {
        return futureold$unpack(slot);
    }

    @ModifyVariable(method = "getStackInSlotOnClosing", at = @At("HEAD"), argsOnly = true)
    private int futureold$unpackOnRemoveNoUpdate(int slot) {
        return futureold$unpack(slot);
    }

    @ModifyVariable(method = "setInventorySlotContents", at = @At("HEAD"), argsOnly = true)
    private int futureold$unpackOnSet(int slot) {
        return futureold$unpack(slot);
    }

    @Inject(method = "readEntityFromNBT", at = @At("TAIL"))
    private void futureold$readLoot(NBTTagCompound tag, CallbackInfo ci) {
        LootContainers.read(this, tag);
    }

    @Inject(method = "writeEntityToNBT", at = @At("TAIL"))
    private void futureold$writeLoot(NBTTagCompound tag, CallbackInfo ci) {
        LootContainers.write(this, tag);
    }
}
