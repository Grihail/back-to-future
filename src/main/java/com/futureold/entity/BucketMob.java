package com.futureold.entity;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** 26.3's Bucketable: a mob a water bucket takes up and a bucket of it lets out (item/ItemMobBucket). */
public interface BucketMob {

    /** saveToBucketTag: what it keeps in the bucket (its name and BucketEntityData). */
    void saveToBucketTag(ItemStack bucket);

    /** loadFromBucketTag: of the bucket's BucketEntityData. */
    void loadFromBucketTag(NBTTagCompound data);

    /** Whether letting it out of a bucket finalizes it like a spawn egg would. */
    default boolean finalizeFromBucket() {
        return true;
    }

    /** setFromBucket(true): let out of a bucket, it stays. */
    void setFromBucket(boolean fromBucket);

    /** Bucketable.bucketMobPickup: a water bucket takes it up, with its pickup sound; the filled bucket in the hand. */
    static boolean pickUp(net.minecraft.entity.EntityLiving mob, net.minecraft.entity.player.EntityPlayer player,
        ItemStack bucket, String pickupSound) {
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null || held.getItem() != net.minecraft.init.Items.water_bucket || !mob.isEntityAlive()) {
            return false;
        }
        mob.playSound(pickupSound, 1.0F, 1.0F);
        if (!mob.worldObj.isRemote) {
            ((BucketMob) mob).saveToBucketTag(bucket);
            com.futureold.advancement.Triggers.filledBucket(player, bucket);
            // ItemUtils.createFilledResult
            if (player.capabilities.isCreativeMode) {
                if (!player.inventory.hasItemStack(bucket)) {
                    player.inventory.addItemStackToInventory(bucket);
                }
            } else if (--held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, bucket);
            } else if (!player.inventory.addItemStackToInventory(bucket)) {
                player.dropPlayerItemWithRandomChoice(bucket, false);
            }
            mob.setDead();
        }
        return true;
    }

    /** Bucketable.saveDefaultDataToBucketTag: its name, persistence and health (the rest 1.7.10 has no flags of). */
    static NBTTagCompound saveDefault(net.minecraft.entity.EntityLiving mob, ItemStack bucket) {
        if (mob.hasCustomNameTag()) {
            bucket.setStackDisplayName(mob.getCustomNameTag());
        }
        NBTTagCompound data = new NBTTagCompound();
        if (mob.isNoDespawnRequired()) {
            data.setBoolean("PersistenceRequired", true);
        }
        data.setFloat("Health", mob.getHealth());
        if (!bucket.hasTagCompound()) {
            bucket.setTagCompound(new NBTTagCompound());
        }
        bucket.getTagCompound()
            .setTag("BucketEntityData", data);
        return data;
    }

    /** Bucketable.loadDefaultDataFromBucketTag. */
    static void loadDefault(net.minecraft.entity.EntityLiving mob, NBTTagCompound data) {
        if (data.getBoolean("PersistenceRequired")) {
            mob.func_110163_bv();
        }
        if (data.hasKey("Health")) {
            mob.setHealth(data.getFloat("Health"));
        }
    }
}
