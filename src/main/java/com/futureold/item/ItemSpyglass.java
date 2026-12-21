package com.futureold.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.grihail.modernposes.api.ScopeItem;

/** Spyglass: looked through for up to 1200 ticks. */
public class ItemSpyglass extends Item implements ScopeItem {

    public static final int USE_DURATION = 1200;

    public ItemSpyglass() {
        setMaxStackSize(1);
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.none;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.playSound(FutureOld.MOD_ID + ":item.spyglass.use", 1.0F, 1.0F);
        player.addStat(StatList.objectUseStats[Item.getIdFromItem(this)], 1);
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        return stack;
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        stopUsing(player);
        return stack;
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int remaining) {
        stopUsing(player);
    }

    private static void stopUsing(EntityPlayer player) {
        player.playSound(FutureOld.MOD_ID + ":item.spyglass.stop_using", 1.0F, 1.0F);
    }
}
