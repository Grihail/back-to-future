package com.futureold.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.world.World;

/** Honey bottle: drink in 2 s even when full, cures poison, gives the bottle back. */
public class ItemHoneyBottle extends ItemFood {

    public ItemHoneyBottle() {
        super(6, 0.1F, false);
        setAlwaysEdible();
        setMaxStackSize(16);
        setContainerItem(Items.glass_bottle);
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 40;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.drink;
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        player.getFoodStats()
            .func_151686_a(this, stack);
        onFoodEaten(stack, world, player);
        if (!world.isRemote) {
            player.removePotionEffect(Potion.poison.id);
        }
        if (player.capabilities.isCreativeMode) {
            return stack;
        }
        if (stack.stackSize <= 0) {
            return new ItemStack(Items.glass_bottle);
        }
        if (!player.inventory.addItemStackToInventory(new ItemStack(Items.glass_bottle))) {
            player.dropPlayerItemWithRandomChoice(new ItemStack(Items.glass_bottle), false);
        }
        return stack;
    }
}
