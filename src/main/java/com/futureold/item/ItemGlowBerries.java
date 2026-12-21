package com.futureold.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import com.futureold.block.ModBlocks;

/** Glow berries and sweet berries: food that also plants its block. */
public class ItemGlowBerries extends ItemFood {

    private final String plant;

    public ItemGlowBerries(String plant) {
        super(2, 0.1F, false);
        this.plant = plant;
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        Block vines = ModBlocks.get(this.plant);
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
        }
        if (vines == null || !player.canPlayerEdit(x, y, z, side, stack)
            || !world.canPlaceEntityOnSide(vines, x, y, z, false, side, player, stack)) {
            return false;
        }
        if (!world.isRemote) {
            world.setBlock(x, y, z, vines, 0, 3);
            vines.onBlockPlacedBy(world, x, y, z, player, stack);
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            vines.stepSound.func_150496_b(),
            (vines.stepSound.getVolume() + 1.0F) / 2.0F,
            vines.stepSound.getPitch() * 0.8F);
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return true;
    }

}
