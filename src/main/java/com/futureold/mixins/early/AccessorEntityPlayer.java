package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * EntityPlayer.itemInUse on both sides: getItemInUse() is client-only (@SideOnly), and a dedicated server has no such
 * method (NoSuchMethodError on the first hit of a player).
 */
@Mixin(EntityPlayer.class)
public interface AccessorEntityPlayer {

    @Accessor("itemInUse")
    ItemStack futureold$itemInUse();

    /** getItemInUseDuration() is client-only too: it is the stack's use duration minus this. */
    @Accessor("itemInUseCount")
    int futureold$itemInUseCount();
}
