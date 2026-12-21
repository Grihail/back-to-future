package com.futureold.item;

import java.util.Random;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.EntityAbstractWindCharge;
import com.futureold.entity.EntityWindCharge;

/** Wind charge item: thrown where the player looks, 10-tick cooldown, shot by dispensers. */
public class ItemWindCharge extends Item {

    private static final String COOLDOWN = FutureOld.MOD_ID + ":wind_charge_cooldown";
    private static final float PROJECTILE_SHOOT_POWER = 1.5F;

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        long now = world.getTotalWorldTime();
        if (now < player.getEntityData()
            .getLong(COOLDOWN)) {
            return stack;
        }
        player.getEntityData()
            .setLong(COOLDOWN, now + 10);
        if (!world.isRemote) {
            EntityWindCharge charge = new EntityWindCharge(
                world,
                player,
                player.posX,
                player.boundingBox.minY + player.getEyeHeight(),
                player.posZ);
            shootFromRotation(charge, player, player.rotationPitch, player.rotationYaw, PROJECTILE_SHOOT_POWER, 1.0F);
            world.spawnEntityInWorld(charge);
        }
        world.playSoundEffect(
            player.posX,
            player.posY,
            player.posZ,
            FutureOld.MOD_ID + ":entity.wind_charge.throw",
            0.5F,
            0.4F / (world.rand.nextFloat() * 0.4F + 0.8F));
        if (world.isRemote) {
            player.swingItem();
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return stack;
    }

    /** Shoots along the given angles at the power, adding the shooter's movement. */
    private static void shootFromRotation(EntityAbstractWindCharge charge, Entity source, float xRot, float yRot,
        float pow, float uncertainty) {
        float rad = (float) (Math.PI / 180.0D);
        float xd = -MathHelper.sin(yRot * rad) * MathHelper.cos(xRot * rad);
        float yd = -MathHelper.sin(xRot * rad);
        float zd = MathHelper.cos(yRot * rad) * MathHelper.cos(xRot * rad);
        shoot(charge, xd, yd, zd, pow, uncertainty);
        // getKnownMovement: how far it moved since its last tick
        charge.motionX += source.posX - source.prevPosX;
        charge.motionY += source.onGround ? 0.0D : source.posY - source.prevPosY;
        charge.motionZ += source.posZ - source.prevPosZ;
    }

    /** Shoots along a direction with a little random spread. */
    public static void shoot(Entity projectile, double xd, double yd, double zd, float pow, float uncertainty) {
        Random random = projectile.worldObj.rand;
        double l = Math.sqrt(xd * xd + yd * yd + zd * zd);
        if (l >= 1.0E-4D) {
            xd /= l;
            yd /= l;
            zd /= l;
        } else {
            xd = yd = zd = 0.0D;
        }
        double spread = 0.0172275D * uncertainty;
        xd = (xd + spread * (random.nextDouble() - random.nextDouble())) * pow;
        yd = (yd + spread * (random.nextDouble() - random.nextDouble())) * pow;
        zd = (zd + spread * (random.nextDouble() - random.nextDouble())) * pow;
        projectile.motionX = xd;
        projectile.motionY = yd;
        projectile.motionZ = zd;
        double sd = Math.sqrt(xd * xd + zd * zd);
        projectile.rotationYaw = projectile.prevRotationYaw = (float) (Math.atan2(xd, zd) * 180.0D / Math.PI);
        projectile.rotationPitch = projectile.prevRotationPitch = (float) (Math.atan2(yd, sd) * 180.0D / Math.PI);
    }

    /** The dispenser's (ProjectileDispenseBehavior with WindChargeItem.createDispenseConfig). */
    public static void registerDispensing(Item item) {
        BlockDispenser.dispenseBehaviorRegistry.putObject(item, new Dispense());
    }

    private static final class Dispense extends BehaviorDefaultDispenseItem {

        @Override
        protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            World world = source.getWorld();
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            // DispenserBlock.getDispensePosition(source, 1.0, ZERO)
            double x = source.getX() + facing.getFrontOffsetX();
            double y = source.getY() + facing.getFrontOffsetY();
            double z = source.getZ() + facing.getFrontOffsetZ();
            Random random = world.rand;
            double dx = facing.getFrontOffsetX() + 0.11485D * (random.nextDouble() - random.nextDouble());
            double dy = facing.getFrontOffsetY() + 0.11485D * (random.nextDouble() - random.nextDouble());
            double dz = facing.getFrontOffsetZ() + 0.11485D * (random.nextDouble() - random.nextDouble());
            EntityWindCharge charge = new EntityWindCharge(world, x, y, z, dx, dy, dz);
            charge.motionX = dx;
            charge.motionY = dy;
            charge.motionZ = dz;
            world.spawnEntityInWorld(charge);
            stack.splitStack(1);
            return stack;
        }

        /** Level event 1051: the throw's sound. */
        @Override
        protected void playDispenseSound(IBlockSource source) {
            World world = source.getWorld();
            world.playSoundEffect(
                source.getX(),
                source.getY(),
                source.getZ(),
                FutureOld.MOD_ID + ":entity.wind_charge.throw",
                0.5F,
                0.4F / (world.rand.nextFloat() * 0.4F + 0.8F));
        }
    }
}
