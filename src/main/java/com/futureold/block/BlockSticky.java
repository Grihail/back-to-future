package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.content.Spec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Slime and honey blocks: pistons pull what sticks, slime bounces, honey slows and slides. */
public class BlockSticky extends BlockModelCube {

    final boolean honey;

    public boolean isHoney() {
        return this.honey;
    }

    BlockSticky(Spec.BlockSpec spec, Material material) {
        super(spec, material);
        this.honey = "honey".equals(spec.variants.get(0).special);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRenderBlockPass() {
        return 1;
    }

    /** Honey's: 26.3's column 14 wide, 15 high. */
    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        if (!this.honey) {
            return super.getCollisionBoundingBoxFromPool(world, x, y, z);
        }
        float p = 1.0F / 16;
        return AxisAlignedBB.getBoundingBox(x + p, y, z + p, x + 1 - p, y + 15 * p, z + 1 - p);
    }

    // ------------------------------------------------------------------ falling on it

    @Override
    public void onFallenUpon(World world, int x, int y, int z, Entity entity, float distance) {
        if (this.honey) {
            honeyFall(world, entity);
            return;
        }
        // 26.3's fallOn: no damage; the bounce, when falling faster than gravity pulls
        entity.fallDistance = 0.0F;
        if (!entity.isSneaking() && entity.motionY < -0.08D) {
            ((Stuck) entity).futureold$bounce(-entity.motionY * (entity instanceof EntityLivingBase ? 1.0D : 0.8D));
        }
    }

    /** HoneyBlock.fallOn: its slide sound, ten of its particles, a fifth of the damage. */
    private void honeyFall(World world, Entity entity) {
        if (world.isRemote) {
            particles(world, entity, 10);
        } else {
            world.playSoundAtEntity(entity, FutureOld.MOD_ID + ":block.honey_block.slide", 1.0F, 1.0F);
        }
        // its fall sound: the landing's, with the fifth of the damage (MixinEntityLivingBaseFall)
        entity.fallDistance *= 0.2F;
    }

    // ------------------------------------------------------------------ sliding down honey's sides

    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        if (this.honey && slidingDown(x, y, z, entity)) {
            slide(entity);
            // maybeDoSlideAchievement
            if (entity instanceof net.minecraft.entity.player.EntityPlayerMP && world.getTotalWorldTime() % 20L == 0L) {
                com.futureold.advancement.Triggers
                    .block((net.minecraft.entity.player.EntityPlayer) entity, "slide_down_block", world, x, y, z);
            }
            if (entity instanceof EntityLivingBase || entity instanceof EntityMinecart
                || entity instanceof EntityTNTPrimed
                || entity instanceof EntityBoat) {
                if (world.rand.nextInt(5) == 0 && !world.isRemote) {
                    world.playSoundAtEntity(entity, FutureOld.MOD_ID + ":block.honey_block.slide", 1.0F, 1.0F);
                }
                if (world.rand.nextInt(5) == 0 && world.isRemote) {
                    particles(world, entity, 5);
                }
            }
        }
    }

    /** 26.3's motion before its gravity and drag (1.7.10 applies them in the same order). */
    private static double oldDeltaY(double dy) {
        return dy / 0.98F + 0.08D;
    }

    private static double newDeltaY(double dy) {
        return (dy - 0.08D) * 0.98F;
    }

    /** HoneyBlock.isSlidingDown: in the air, below its top, falling, against one of its sides. */
    private static boolean slidingDown(int x, int y, int z, Entity entity) {
        if (entity.onGround || entity.boundingBox.minY > y + 0.9375D - 1.0E-7D || oldDeltaY(entity.motionY) >= -0.08D) {
            return false;
        }
        double dx = Math.abs(x + 0.5D - entity.posX);
        double dz = Math.abs(z + 0.5D - entity.posZ);
        double overlap = 0.4375D + entity.width / 2.0F;
        return dx + 1.0E-7D > overlap || dz + 1.0E-7D > overlap;
    }

    /** HoneyBlock.doSlideMovement: down at 0.05 a tick, slowed sideways as much when falling fast. */
    private static void slide(Entity entity) {
        double old = oldDeltaY(entity.motionY);
        if (old < -0.13D) {
            double f = -0.05D / old;
            entity.motionX *= f;
            entity.motionZ *= f;
        }
        entity.motionY = newDeltaY(-0.05D);
        entity.fallDistance = 0.0F;
    }

    /** HoneyBlock.showParticles: honey's block particles at the entity. */
    private void particles(World world, Entity entity, int count) {
        String name = "blockcrack_" + Block.getIdFromBlock(this) + "_0";
        for (int i = 0; i < count; i++) {
            world.spawnParticle(name, entity.posX, entity.boundingBox.minY, entity.posZ, 0.0D, 0.0D, 0.0D);
        }
    }

    // ------------------------------------------------------------------ for Sticky

    /** 26.3's speedFactor (honey 0.4). */
    float speedFactor() {
        return this.honey ? 0.4F : 1.0F;
    }

    /** 26.3's jumpFactor (honey 0.5). */
    float jumpFactor() {
        return this.honey ? 0.5F : 1.0F;
    }

    /** 26.3's isRedstoneConductor (a full collision box): slime conducts, honey not. */
    @Override
    public boolean isNormalCube(IBlockAccess world, int x, int y, int z) {
        return !this.honey;
    }

    private static float factorAt(World world, int x, int y, int z, boolean jump) {
        Block b = world.getBlock(x, y, z);
        if (!(b instanceof BlockSticky)) {
            return 1.0F;
        }
        return jump ? ((BlockSticky) b).jumpFactor() : ((BlockSticky) b).speedFactor();
    }

    /** Entity.getBlockSpeedFactor / getBlockJumpFactor: the block at the feet, else the one under them. */
    public static float factor(Entity e, boolean jump) {
        int x = MathHelper.floor_double(e.posX);
        int z = MathHelper.floor_double(e.posZ);
        float here = factorAt(e.worldObj, x, MathHelper.floor_double(e.boundingBox.minY), z, jump);
        return here != 1.0F ? here
            : factorAt(e.worldObj, x, MathHelper.floor_double(e.boundingBox.minY - 0.500001D), z, jump);
    }

    /** Slows entities walking on slime or honey after their move. */
    public static void afterMove(Entity e) {
        if (e.worldObj == null || e.noClip) {
            return;
        }
        if (e.onGround && !e.isSneaking()) {
            Block on = e.worldObj.getBlock(
                MathHelper.floor_double(e.posX),
                MathHelper.floor_double(e.boundingBox.minY - 0.2D),
                MathHelper.floor_double(e.posZ));
            double dy = Math.abs(e.motionY);
            if (on instanceof BlockSticky && !((BlockSticky) on).honey && dy < 0.1D) {
                double scale = 0.4D + dy * 0.2D;
                e.motionX *= scale;
                e.motionZ *= scale;
            }
        }
        float speed = factor(e, false);
        if (speed != 1.0F) {
            e.motionX *= speed;
            e.motionZ *= speed;
        }
    }
}
