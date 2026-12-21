package com.futureold.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import com.futureold.block.ModBlocks;

/** Bamboo item: adds a stalk on bamboo or its sapling, plants a sapling on the ground. */
public class ItemBamboo extends Item {

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
        }
        Block stalk = ModBlocks.get("bamboo");
        Block sapling = ModBlocks.get("bamboo_sapling");
        if (!player.canPlayerEdit(x, y, z, side, stack) || !world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            return false;
        }
        Block below = world.getBlock(x, y - 1, z);
        Block block;
        int meta = 0;
        if (below == sapling) {
            block = stalk;
        } else if (below == stalk) {
            block = stalk;
            meta = world.getBlockMetadata(x, y - 1, z) & 1;
        } else if (sapling.canPlaceBlockAt(world, x, y, z)) {
            block = sapling;
        } else {
            return false;
        }
        if (!world.isRemote) {
            world.setBlock(x, y, z, block, meta, 3);
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            block.stepSound.func_150496_b(),
            (block.stepSound.getVolume() + 1.0F) / 2.0F,
            block.stepSound.getPitch() * 0.8F);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return true;
    }

}
