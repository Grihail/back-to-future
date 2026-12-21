package com.futureold.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.EntityCushion;

/** Cushion item: placed at the top's exact height, turned in 90 degree steps. */
public class ItemCushion extends Item {

    private final int color;

    public ItemCushion(int color) {
        this.color = color;
        setMaxStackSize(16);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float hx,
        float hy, float hz) {
        Block block = world.getBlock(x, y, z);
        double top = y + hy;
        int face = side;
        if (EntityCushion.usesCollision(block)) {
            MovingObjectPosition hit = EntityCushion
                .hitCollision(world, x, y, z, Vec3.createVectorHelper(x + hx, y + hy, z + hz), player.getLook(1.0F));
            if (hit != null) {
                top = hit.hitVec.yCoord;
                face = hit.sideHit;
            }
        } else if (side == 1) {
            // The server has the click in steps of 1/16: the top of the block's box, where the click is that near it
            block.setBlockBoundsBasedOnState(world, x, y, z);
            double max = block.getBlockBoundsMaxY();
            if (Math.abs(hy - max) < 0.0625D) {
                top = y + max;
            }
        }
        if (face != 1 || !player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        double cx = x + 0.5D, cz = z + 0.5D;
        AxisAlignedBB box = EntityCushion.boxAt(cx, top, cz);
        if (!EntityCushion.canBePlacedAt(world, box) || !world.getEntitiesWithinAABB(EntityCushion.class, box)
            .isEmpty()) {
            return false;
        }
        if (!world.isRemote) {
            float yaw = (MathHelper.floor_double(player.rotationYaw / 90.0F + 0.5D) & 3) * 90.0F;
            EntityCushion cushion = new EntityCushion(world, cx, top, cz, yaw, this.color);
            if (stack.hasDisplayName()) {
                cushion.setName(stack.getDisplayName());
            }
            world.spawnEntityInWorld(cushion);
            cushion.burnIfInFire();
            world.playSoundEffect(cx, top, cz, FutureOld.MOD_ID + ":entity.cushion.place", 0.75F, 0.8F);
        }
        stack.stackSize--;
        return true;
    }

}
