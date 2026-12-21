package com.futureold.entity;

import java.util.List;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.IShearable;

import com.futureold.FutureOld;
import com.futureold.block.BlockBeehive;
import com.futureold.block.Vibrations;

/** Dispenser shears: shear a full beehive, cut leads, or shear a mob in front; else click as it fails. */
public final class ShearsDispensing extends BehaviorDefaultDispenseItem {

    private boolean success;

    private ShearsDispensing() {}

    public static void register() {
        BlockDispenser.dispenseBehaviorRegistry.putObject(Items.shears, new ShearsDispensing());
    }

    @Override
    protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
        World world = source.getWorld();
        EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
        int x = source.getXInt() + facing.getFrontOffsetX();
        int y = source.getYInt() + facing.getFrontOffsetY();
        int z = source.getZInt() + facing.getFrontOffsetZ();
        this.success = BlockBeehive.shearFromDispenser(world, x, y, z) || shearEntity(world, x, y, z, stack);
        if (this.success && stack.attemptDamageItem(1, world.rand)) {
            stack.stackSize = 0;
        }
        return stack;
    }

    @Override
    protected void playDispenseSound(IBlockSource source) {
        source.getWorld()
            .playAuxSFX(this.success ? 1000 : 1001, source.getXInt(), source.getYInt(), source.getZInt(), 0);
    }

    /** tryShearEntity. */
    @SuppressWarnings("unchecked")
    private static boolean shearEntity(World world, int x, int y, int z, ItemStack tool) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
        for (Entity e : (List<Entity>) world.getEntitiesWithinAABB(Entity.class, box)) {
            if (Leashes.dropAllLeashConnections(e, null)) {
                world.playSoundEffect(
                    MathHelper.floor_double(e.posX) + 0.5D,
                    MathHelper.floor_double(e.posY) + 0.5D,
                    MathHelper.floor_double(e.posZ) + 0.5D,
                    FutureOld.MOD_ID + ":item.shears.snip",
                    1.0F,
                    1.0F);
                return true;
            }
            if (!e.isEntityAlive()) {
                continue;
            }
            if (e instanceof EntitySulfurCube && ((EntitySulfurCube) e).readyForShearing()) {
                // SulfurCube.shear: its block out
                ((EntitySulfurCube) e).shear();
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 6, null);
                return true;
            }
            if (e instanceof EntityCopperGolem && ((EntityCopperGolem) e).readyForShearing()) {
                ((EntityCopperGolem) e).shear();
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 6, null);
                return true;
            }
            if (e instanceof EntityBogged && ((EntityBogged) e).readyForShearing()) {
                ((EntityBogged) e).shear();
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 6, null);
                return true;
            }
            int ex = MathHelper.floor_double(e.posX);
            int ey = MathHelper.floor_double(e.posY);
            int ez = MathHelper.floor_double(e.posZ);
            if (e instanceof IShearable && ((IShearable) e).isShearable(tool, world, ex, ey, ez)) {
                for (ItemStack drop : ((IShearable) e).onSheared(tool, world, ex, ey, ez, 0)) {
                    EntityItem item = e.entityDropItem(drop, 1.0F);
                    if (item != null) {
                        item.motionY += world.rand.nextFloat() * 0.05F;
                        item.motionX += (world.rand.nextFloat() - world.rand.nextFloat()) * 0.1F;
                        item.motionZ += (world.rand.nextFloat() - world.rand.nextFloat()) * 0.1F;
                    }
                }
                Vibrations.emit(world, x + 0.5D, y + 0.5D, z + 0.5D, 6, null);
                return true;
            }
        }
        return false;
    }
}
