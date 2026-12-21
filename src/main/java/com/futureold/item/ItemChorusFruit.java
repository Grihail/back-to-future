package com.futureold.item;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.compat.Height;

/** Chorus fruit: edible when full, teleports the eater, one second cooldown. */
public class ItemChorusFruit extends ItemFood {

    private static final String COOLDOWN = FutureOld.MOD_ID + ":chorus_fruit_cooldown";
    private static final float DIAMETER = 16.0F;

    public ItemChorusFruit() {
        super(4, 0.3F, false);
        setAlwaysEdible();
    }

    private static boolean coolingDown(EntityPlayer player) {
        return player.worldObj.getTotalWorldTime() < player.getEntityData()
            .getLong(COOLDOWN);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        return coolingDown(player) ? stack : super.onItemRightClick(stack, world, player);
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        ItemStack out = super.onEaten(stack, world, player);
        player.getEntityData()
            .setLong(COOLDOWN, world.getTotalWorldTime() + 20);
        return out;
    }

    @Override
    protected void onFoodEaten(ItemStack stack, World world, EntityPlayer player) {
        teleportRandomly(player);
    }

    /** Teleports randomly within 8 blocks, up to 16 tries, with sound and particles. */
    public static void teleportRandomly(EntityLivingBase user) {
        World world = user.worldObj;
        if (world.isRemote) {
            return;
        }
        for (int attempt = 0; attempt < 16; attempt++) {
            double x = user.posX + (user.getRNG()
                .nextDouble() - 0.5D) * DIAMETER;
            double y = MathHelper.clamp_double(
                user.posY + (user.getRNG()
                    .nextDouble() - 0.5D) * DIAMETER,
                Height.minY(world),
                Height.isCubic(world) ? Height.maxY(world) : world.getActualHeight() - 1);
            double z = user.posZ + (user.getRNG()
                .nextDouble() - 0.5D) * DIAMETER;
            if (user.ridingEntity != null) {
                user.mountEntity(null);
            }
            int fx = MathHelper.floor_double(user.posX);
            int fy = MathHelper.floor_double(user.posY);
            int fz = MathHelper.floor_double(user.posZ);
            if (randomTeleport(user, x, y, z)) {
                world.playSoundEffect(
                    user.posX,
                    user.posY,
                    user.posZ,
                    FutureOld.MOD_ID + (user instanceof com.futureold.entity.EntityFox ? ":entity.fox.teleport"
                        : ":item.chorus_fruit.teleport"),
                    1.0F,
                    1.0F);
                // Its directional particles from the old place to the new (26.3's level event 2017)
                world.playAuxSFX(
                    com.futureold.entity.Potions.TELEPORT,
                    fx,
                    fy,
                    fz,
                    pack(
                        MathHelper.floor_double(user.posX) - fx,
                        MathHelper.floor_double(user.posY) - fy,
                        MathHelper.floor_double(user.posZ) - fz));
                user.fallDistance = 0.0F;
                return;
            }
        }
    }

    /** BlockUtil.clampedPackDifferenceInPosition (127 each way). */
    private static int pack(int dx, int dy, int dz) {
        dx = MathHelper.clamp_int(dx, -127, 127) + 127;
        dy = MathHelper.clamp_int(dy, -127, 127) + 127;
        dz = MathHelper.clamp_int(dz, -127, 127) + 127;
        return dx << 16 | dy << 8 | dz;
    }

    /** LivingEntity.randomTeleport: down to a block that stops movement, there if it fits out of liquids. */
    @SuppressWarnings("rawtypes")
    static boolean randomTeleport(EntityLivingBase player, double x, double yy, double z) {
        World world = player.worldObj;
        double y = yy;
        int bx = MathHelper.floor_double(x);
        int by = MathHelper.floor_double(y);
        int bz = MathHelper.floor_double(z);
        if (!world.blockExists(bx, by, bz)) {
            return false;
        }
        int floor = Height.scanFloor(world, by);
        while (by > floor) {
            by--;
            if (world.getBlock(bx, by, bz)
                .getMaterial()
                .blocksMovement()) {
                // makeBoundingBox with the feet there
                double hw = player.width / 2.0D;
                AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x - hw, y, z - hw, x + hw, y + player.height, z + hw);
                List cols = world.getCollidingBoundingBoxes(player, box);
                if (!cols.isEmpty() || world.isAnyLiquid(box)) {
                    return false;
                }
                if (player instanceof EntityPlayerMP) {
                    ((EntityPlayerMP) player).playerNetServerHandler
                        .setPlayerLocation(x, y, z, player.rotationYaw, player.rotationPitch);
                } else {
                    player.setPositionAndUpdate(x, y, z);
                    // a pathfinding mob's navigation stops
                    if (player instanceof com.futureold.entity.ai.AiMob) {
                        ((com.futureold.entity.ai.AiMob) player).ai().navigation.stop();
                    }
                }
                return true;
            }
            y--;
        }
        return false;
    }

}
