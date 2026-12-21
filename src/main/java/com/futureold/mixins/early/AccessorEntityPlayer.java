package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accessor for itemInUse, since getItemInUse() is client-only and missing on a dedicated server. */
@Mixin(EntityPlayer.class)
public interface AccessorEntityPlayer {

    @Accessor("itemInUse")
    ItemStack futureold$itemInUse();

    /** getItemInUseDuration() is client-only too: it is the stack's use duration minus this. */
    @Accessor("itemInUseCount")
    int futureold$itemInUseCount();
}
