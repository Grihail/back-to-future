package com.futureold.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Direction;
import net.minecraft.world.World;

import com.futureold.entity.EntityFlatFrame;
import com.futureold.entity.EntityGlowItemFrame;

/** Glow item frame item: places a glow frame on a wall, floor or ceiling. */
public class ItemGlowItemFrame extends Item {

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hx, float hy, float hz) {
        if (side <= 1) {
            return EntityFlatFrame.placeFlat(stack, player, world, x, y, z, side, true);
        }
        EntityGlowItemFrame frame = new EntityGlowItemFrame(world, x, y, z, Direction.facingToDirection[side]);
        if (!player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        if (frame.onValidSurface()) {
            if (!world.isRemote) {
                world.spawnEntityInWorld(frame);
                EntityFlatFrame.placeSound(world, x, y, z, side, true);
            }
            stack.stackSize--;
        }
        return true;
    }
}
