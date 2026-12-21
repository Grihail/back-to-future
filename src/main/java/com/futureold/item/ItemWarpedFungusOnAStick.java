package com.futureold.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.world.World;

import com.futureold.entity.EntityStrider;

/** Warped fungus on a stick: steers and boosts a ridden strider, turns back into a fishing rod when worn out. */
public class ItemWarpedFungusOnAStick extends Item {

    private static final int CONSUME_ITEM_DAMAGE = 1;

    public ItemWarpedFungusOnAStick() {
        setMaxStackSize(1);
        setMaxDamage(100);
        setFull3D();
    }

    @Override
    public boolean shouldRotateAroundWhenRendering() {
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            return stack;
        }
        if (player.ridingEntity instanceof EntityStrider) {
            EntityStrider strider = (EntityStrider) player.ridingEntity;
            if (strider.getControllingPassenger() == player && strider.boost()) {
                stack.damageItem(CONSUME_ITEM_DAMAGE, player);
                if (stack.stackSize <= 0) {
                    ItemStack rod = new ItemStack(Items.fishing_rod);
                    rod.setTagCompound(stack.getTagCompound());
                    return rod;
                }
                return stack;
            }
        }
        player.addStat(StatList.objectUseStats[Item.getIdFromItem(this)], 1);
        return stack;
    }
}
