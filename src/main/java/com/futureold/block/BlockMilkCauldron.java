package com.futureold.block;

import java.util.Random;

import net.minecraft.block.BlockCauldron;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.futureold.FutureOld;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Milk cauldron (not in 26.3): filled and emptied with milk buckets. */
public class BlockMilkCauldron extends BlockCauldron {

    public BlockMilkCauldron() {
        setBlockTextureName("cauldron");
        setHardness(2.0F);
        setBlockName(FutureOld.MOD_ID + ".milk_cauldron");
    }

    @Override
    public int getRenderType() {
        return BlockLavaCauldron.renderType;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy,
        float hz) {
        ItemStack held = player.getCurrentEquippedItem();
        if (held == null || held.getItem() != Items.bucket) {
            return true;
        }
        if (!world.isRemote) {
            world.setBlock(x, y, z, Blocks.cauldron, 0, 3);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":item.bucket.fill", 1.0F, 1.0F);
            if (!player.capabilities.isCreativeMode) {
                if (--held.stackSize <= 0) {
                    player.inventory
                        .setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.milk_bucket));
                } else if (!player.inventory.addItemStackToInventory(new ItemStack(Items.milk_bucket))) {
                    player.dropPlayerItemWithRandomChoice(new ItemStack(Items.milk_bucket), false);
                }
            }
        }
        return true;
    }

    @Override
    public void fillWithRain(World world, int x, int y, int z) {}

    @Override
    public int getComparatorInputOverride(World world, int x, int y, int z, int side) {
        return 3;
    }

    @Override
    public Item getItemDropped(int meta, Random random, int fortune) {
        return Items.cauldron;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Item getItem(World world, int x, int y, int z) {
        return Items.cauldron;
    }

}
