package com.futureold.item;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.entity.EntityIceBall;

/** Ice ball item: thrown where the player looks; dispensers shoot it too. */
public class ItemIceBall extends Item {

    /** IceBallItem.PROJECTILE_SHOOT_POWER. */
    private static final float PROJECTILE_SHOOT_POWER = 1.5F;

    public ItemIceBall() {
        setMaxStackSize(16);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        world.playSoundEffect(
            player.posX,
            player.posY,
            player.posZ,
            FutureOld.MOD_ID + ":entity.ice_ball.throw",
            0.5F,
            0.4F / (world.rand.nextFloat() * 0.4F + 0.8F));
        if (!world.isRemote) {
            EntityIceBall ball = new EntityIceBall(world, player);
            // Direction from the angles plus the thrower's own movement
            float rad = (float) (Math.PI / 180.0D);
            float xRot = player.rotationPitch;
            float yRot = player.rotationYaw;
            ItemWindCharge.shoot(
                ball,
                -MathHelper.sin(yRot * rad) * MathHelper.cos(xRot * rad),
                -MathHelper.sin(xRot * rad),
                MathHelper.cos(yRot * rad) * MathHelper.cos(xRot * rad),
                PROJECTILE_SHOOT_POWER,
                1.0F);
            ball.motionX += player.posX - player.prevPosX;
            ball.motionY += player.onGround ? 0.0D : player.posY - player.prevPosY;
            ball.motionZ += player.posZ - player.prevPosZ;
            world.spawnEntityInWorld(ball);
        }
        if (world.isRemote) {
            player.swingItem();
        }
        if (!player.capabilities.isCreativeMode) {
            stack.stackSize--;
        }
        return stack;
    }

    /** default_projectile's dispensing (asProjectile: an ice ball at the place). */
    public static void registerDispensing(Item item) {
        BlockDispenser.dispenseBehaviorRegistry.putObject(item, new Dispense());
    }

    private static final class Dispense extends BehaviorDefaultDispenseItem {

        @Override
        protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            World world = source.getWorld();
            EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
            // DispenserBlock.getDispensePosition(source, 0.7, (0, 0.1, 0))
            double x = source.getX() + 0.7D * facing.getFrontOffsetX();
            double y = source.getY() + 0.7D * facing.getFrontOffsetY() + 0.1D;
            double z = source.getZ() + 0.7D * facing.getFrontOffsetZ();
            EntityIceBall ball = new EntityIceBall(world, x, y, z);
            ItemWindCharge
                .shoot(ball, facing.getFrontOffsetX(), facing.getFrontOffsetY(), facing.getFrontOffsetZ(), 1.1F, 6.0F);
            world.spawnEntityInWorld(ball);
            stack.splitStack(1);
            return stack;
        }

        /** DISPENSER_LAUNCH (1.0, 1.2): 1.7.10's level event 1002. */
        @Override
        protected void playDispenseSound(IBlockSource source) {
            source.getWorld()
                .playAuxSFX(1002, source.getXInt(), source.getYInt(), source.getZInt(), 0);
        }
    }
}
