package com.futureold.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemSeeds;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import com.futureold.block.ModBlocks;

/**
 * 26.3's seeds of a crop (an ItemNameBlockItem of it: the torchflower seeds, the pitcher pod): used on a block, it puts
 * the crop where BlockItem.place does (the block used on if replaceable, else beside the face used) when the crop may
 * stand there (canSurvive: farmland, light) and no entity is in its way, with its place sound. It is 1.7.10's ItemSeeds,
 * which chickens breed with (chicken_food has both).
 */
public class ItemModSeeds extends ItemSeeds {

    private final String crop;

    public ItemModSeeds(String crop) {
        super(ModBlocks.get(crop), Blocks.farmland);
        this.crop = crop;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        Block block = ModBlocks.get(this.crop);
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
        }
        if (stack.stackSize <= 0 || !player.canPlayerEdit(x, y, z, side, stack)
            || !world.getBlock(x, y, z)
                .isReplaceable(world, x, y, z)
            || !block.canPlaceBlockAt(world, x, y, z)) {
            return false;
        }
        AxisAlignedBB box = block.getCollisionBoundingBoxFromPool(world, x, y, z);
        if (box != null && !world.checkNoEntityCollision(box)) {
            return false;
        }
        if (!world.isRemote) {
            world.setBlock(x, y, z, block, 0, 3);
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
