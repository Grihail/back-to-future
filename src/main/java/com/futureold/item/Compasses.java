package com.futureold.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.block.ModBlocks;
import com.futureold.compat.Height;

/** Lodestone compass on vanilla's compass, with its tracker kept in the stack's tag. */
public final class Compasses {

    public static final String TRACKER = "LodestoneTracker";

    private Compasses() {}

    public static boolean isLodestoneCompass(ItemStack stack) {
        return stack != null && stack.getItem() == Items.compass
            && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey(TRACKER, 10);
    }

    /** The tracker's target {dimension, x, y, z}, or null (none, or not a lodestone compass). */
    public static int[] target(ItemStack stack) {
        if (!isLodestoneCompass(stack)) {
            return null;
        }
        NBTTagCompound tracker = stack.getTagCompound()
            .getCompoundTag(TRACKER);
        if (!tracker.hasKey("target", 10)) {
            return null;
        }
        NBTTagCompound target = tracker.getCompoundTag("target");
        int[] pos = target.getIntArray("pos");
        return pos.length == 3 ? new int[] { target.getInteger("dimension"), pos[0], pos[1], pos[2] } : null;
    }

    /** LodestoneTracker(Optional target, tracked): target null for none. */
    private static void setTracker(ItemStack stack, int[] target, boolean tracked) {
        NBTTagCompound tracker = new NBTTagCompound();
        if (target != null) {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("dimension", target[0]);
            t.setIntArray("pos", new int[] { target[1], target[2], target[3] });
            tracker.setTag("target", t);
        }
        tracker.setBoolean("tracked", tracked);
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        stack.getTagCompound()
            .setTag(TRACKER, tracker);
    }

    /** Locks the compass on a lodestone; true if the block is a lodestone. */
    public static boolean useOn(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        if (world.getBlock(x, y, z) != ModBlocks.get("lodestone")) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            FutureOld.MOD_ID + ":item.lodestone_compass.lock",
            1.0F,
            1.0F);
        int[] target = { world.provider.dimensionId, x, y, z };
        boolean creative = player.capabilities.isCreativeMode;
        if (!creative && stack.stackSize == 1) {
            setTracker(stack, target, true);
        } else {
            // transmuteCopy: the compass's other data (name, enchantments) goes along
            ItemStack lodestoneCompass = stack.copy();
            lodestoneCompass.stackSize = 1;
            if (!creative) {
                stack.stackSize--;
            }
            setTracker(lodestoneCompass, target, true);
            if (!player.inventory.addItemStackToInventory(lodestoneCompass)) {
                player.dropPlayerItemWithRandomChoice(lodestoneCompass, false);
            }
        }
        return true;
    }

    /** Drops the target once the lodestone is gone; unloaded chunks keep it. */
    public static void tick(ItemStack stack, World world) {
        if (world.isRemote || !isLodestoneCompass(stack)) {
            return;
        }
        NBTTagCompound tracker = stack.getTagCompound()
            .getCompoundTag(TRACKER);
        boolean tracked = !tracker.hasKey("tracked") || tracker.getBoolean("tracked");
        int[] target = target(stack);
        if (!tracked || target == null || target[0] != world.provider.dimensionId) {
            return;
        }
        int x = target[1], y = target[2], z = target[3];
        if (!Height.isOutside(world, y) && (!world.getChunkProvider()
            .chunkExists(x >> 4, z >> 4) || world.getBlock(x, y, z) == ModBlocks.get("lodestone"))) {
            return;
        }
        setTracker(stack, null, true);
    }

    /** CompassItem.getName: the lodestone compass's own, else null (1.7.10's). */
    public static String name(ItemStack stack) {
        return isLodestoneCompass(stack) ? StatCollector.translateToLocal("item." + FutureOld.MOD_ID + ".lodestone_compass.name")
            : null;
    }
}
