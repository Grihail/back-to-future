package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Target: a projectile hit gives 1-15 power by how close to the face center, for 20 ticks (arrow) or 8. */
public class BlockTarget extends Block {

    private final String[] sprites;
    @SideOnly(Side.CLIENT)
    private IIcon top;
    @SideOnly(Side.CLIENT)
    private IIcon side;

    BlockTarget(Spec.BlockSpec spec, Material material) {
        super(material);
        this.sprites = Variants.sprites(spec.variants.get(0));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerBlockIcons(IIconRegister register) {
        this.top = register.registerIcon(FutureOld.MOD_ID + ":" + this.sprites[0]);
        this.side = register.registerIcon(FutureOld.MOD_ID + ":" + this.sprites[1]);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(int side, int meta) {
        return side < 2 ? this.top : this.side;
    }

    // ------------------------------------------------------------------ hits

    /** An arrow tells the block it stuck in: where it hit is found again along its way. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (world.isRemote || !(entity instanceof EntityArrow)) {
            return;
        }
        Vec3 from = Vec3.createVectorHelper(
            entity.posX - entity.motionX,
            entity.posY - entity.motionY,
            entity.posZ - entity.motionZ);
        Vec3 to = Vec3.createVectorHelper(
            entity.posX + entity.motionX,
            entity.posY + entity.motionY,
            entity.posZ + entity.motionZ);
        MovingObjectPosition hit = collisionRayTrace(world, x, y, z, from, to);
        if (hit != null) {
            hit(world, x, y, z, hit, entity);
        }
    }

    /** Projectile hit: triggers targets, breaks chorus flowers, pots and icicles, rings bells. */
    public static void projectileHit(Entity projectile, MovingObjectPosition hit) {
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return;
        }
        Block b = projectile.worldObj.getBlock(hit.blockX, hit.blockY, hit.blockZ);
        if (b instanceof BlockTarget) {
            ((BlockTarget) b).hit(projectile.worldObj, hit.blockX, hit.blockY, hit.blockZ, hit, projectile);
        }
        if (b instanceof BlockChorusFlower) {
            BlockChorusFlower.projectileHit(projectile.worldObj, hit.blockX, hit.blockY, hit.blockZ, projectile);
        }
        if (b instanceof BlockDecoratedPot) {
            BlockDecoratedPot.projectileHit(projectile.worldObj, hit.blockX, hit.blockY, hit.blockZ, projectile);
        }
        if (b instanceof BlockBell && !projectile.worldObj.isRemote) {
            BlockBell.projectileHit(projectile.worldObj, hit, projectile);
        }
        CaveBlocks.projectileHit(projectile.worldObj, hit.blockX, hit.blockY, hit.blockZ, projectile);
    }

    /** 26.3's onProjectileHit: a hit at a place of a face. */
    public void hit(World world, int x, int y, int z, MovingObjectPosition hit, Entity projectile) {
        if (world.isRemote) {
            return;
        }
        int power = strength(hit);
        Entity owner = com.futureold.advancement.AdvancementEvents.ownerOf(projectile);
        if (owner instanceof net.minecraft.entity.player.EntityPlayer) {
            com.futureold.advancement.Triggers
                .targetHit((net.minecraft.entity.player.EntityPlayer) owner, projectile, power);
        }
        if (world.getBlockMetadata(x, y, z) != 0) {
            return;
        }
        world.setBlockMetadataWithNotify(x, y, z, power, 3);
        world.scheduleBlockUpdate(x, y, z, this, projectile instanceof EntityArrow ? 20 : 8);
    }

    /** getRedstoneStrength: by how far from the face's middle, along the face, it was hit. */
    private static int strength(MovingObjectPosition hit) {
        double dx = Math.abs(frac(hit.hitVec.xCoord) - 0.5D);
        double dy = Math.abs(frac(hit.hitVec.yCoord) - 0.5D);
        double dz = Math.abs(frac(hit.hitVec.zCoord) - 0.5D);
        int side = hit.sideHit;
        double distance = side < 2 ? Math.max(dx, dz) : side < 4 ? Math.max(dx, dy) : Math.max(dy, dz);
        double f = Math.max(0.0D, Math.min(1.0D, (0.5D - distance) / 0.5D));
        return Math.max(1, MathHelper.ceiling_double_int(15.0D * f));
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    @Override
    public void updateTick(World world, int x, int y, int z, Random random) {
        if (world.getBlockMetadata(x, y, z) != 0) {
            world.setBlockMetadataWithNotify(x, y, z, 0, 3);
        }
    }

    /** Moved by a piston it keeps no power (26.3's onPlace). */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        if (!world.isRemote && world.getBlockMetadata(x, y, z) != 0) {
            world.setBlockMetadataWithNotify(x, y, z, 0, 3);
        }
    }

    // ------------------------------------------------------------------ redstone

    @Override
    public boolean canProvidePower() {
        return true;
    }

    /** Returns its own power or the strong power into it, since the target is both a source and a conductor. */
    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        int own = world.getBlockMetadata(x, y, z);
        int through = world instanceof World ? ((World) world).getBlockPowerInput(x, y, z) : 0;
        return Math.max(own, through);
    }

    @Override
    public boolean shouldCheckWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        return false;
    }

    /** A full solid block (torches go on it). */
    @Override
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z,
        net.minecraftforge.common.util.ForgeDirection side) {
        return true;
    }

    @Override
    public int damageDropped(int meta) {
        return 0;
    }
}
