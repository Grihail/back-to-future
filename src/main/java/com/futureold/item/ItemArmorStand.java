package com.futureold.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Facing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.EntityArmorStand;

/** Armor stand item: places a stand facing the player in 45 degree steps. */
public class ItemArmorStand extends Item {

    public ItemArmorStand() {
        setMaxStackSize(16);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        if (side == 0) {
            return false;
        }
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            x += Facing.offsetsXForSide[side];
            y += Facing.offsetsYForSide[side];
            z += Facing.offsetsZForSide[side];
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 2, z + 1);
        if (!player.canPlayerEdit(x, y, z, side, stack) || !world.getCollidingBoundingBoxes(player, box)
            .isEmpty()
            || !world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class, box)
                .isEmpty()) {
            return false;
        }
        if (!world.isRemote) {
            float yaw = MathHelper
                .floor_float((MathHelper.wrapAngleTo180_float(player.rotationYaw - 180.0F) + 22.5F) / 45.0F) * 45.0F;
            world.spawnEntityInWorld(new EntityArmorStand(world, x + 0.5D, y, z + 0.5D, yaw));
            world.playSoundEffect(x + 0.5D, y, z + 0.5D, FutureOld.MOD_ID + ":entity.armor_stand.place", 0.75F, 0.8F);
        }
        stack.stackSize--;
        return true;
    }

}
