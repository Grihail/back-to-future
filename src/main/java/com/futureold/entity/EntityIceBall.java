package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.item.ModItems;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Ice ball: thrown by mobs, falls like a snowball, damage by speed, breaks on hit. */
public class EntityIceBall extends EntityThrowable {

    /** IceBall.BASE_DAMAGE. */
    private static final float BASE_DAMAGE = 1.3F;
    /** The ice ball hitting just now (on the server). */
    private static EntityIceBall hitting;

    public EntityIceBall(World world) {
        super(world);
    }

    /** ThrowableItemProjectile(type, mob, level, stack): at the mob's eyes, 0.1 lower; its thrower. */
    public EntityIceBall(World world, EntityLivingBase thrower) {
        super(world, thrower);
        setPosition(thrower.posX, thrower.boundingBox.minY + thrower.getEyeHeight() - 0.1D, thrower.posZ);
        this.motionX = this.motionY = this.motionZ = 0.0D;
    }

    /** A dispenser's. */
    public EntityIceBall(World world, double x, double y, double z) {
        super(world, x, y, z);
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityIceBall.class, "ice_ball", 75, mod, 64, 10, true);
    }

    /** Its item (getDefaultItem). */
    private static ItemStack item() {
        return ModItems.stack("ice_ball", 1);
    }

    /** The way the ice ball hitting just now flew (its x and z), for the knockback, or null. */
    public static double[] knockbackWay() {
        return hitting == null ? null : new double[] { hitting.motionX, hitting.motionZ };
    }

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        if (this.worldObj.isRemote) {
            return;
        }
        if (hit.entityHit != null) {
            // getDamage: ceil(speed * 1.3)
            float pow = MathHelper.sqrt_double(
                this.motionX * this.motionX + this.motionY * this.motionY + this.motionZ * this.motionZ);
            int damage = MathHelper.ceiling_float_int(Math.max(0.0F, pow * BASE_DAMAGE));
            Entity target = hit.entityHit;
            EntityLivingBase thrower = getThrower();
            hitting = this;
            boolean hurt;
            try {
                hurt = target.attackEntityFrom(DamageSource.causeThrownDamage(this, thrower), damage);
            } finally {
                hitting = null;
            }
            // 1.7.10 pushes nothing hurt by what has no thrower; 26.4's dealDefaultKnockback pushes it
            if (hurt && thrower == null && target instanceof EntityLivingBase) {
                ((EntityLivingBase) target).knockBack(this, damage, -this.motionX, -this.motionZ);
            }
        }
        this.worldObj.setEntityState(this, (byte) 3);
        double x = hit.hitVec != null ? hit.hitVec.xCoord : this.posX;
        double y = hit.hitVec != null ? hit.hitVec.yCoord : this.posY;
        double z = hit.hitVec != null ? hit.hitVec.zCoord : this.posZ;
        this.worldObj.playSoundEffect(
            x,
            y,
            z,
            FutureOld.MOD_ID + ":entity.ice_ball.break",
            0.5F,
            0.4F / (this.rand.nextFloat() * 0.4F + 0.8F));
        setDead();
    }

    /** ThrowableBallProjectile.handleEntityEvent(3): 8 crumbs of its item where it is. */
    @Override
    @SideOnly(Side.CLIENT)
    public void handleHealthUpdate(byte id) {
        if (id != 3) {
            super.handleHealthUpdate(id);
            return;
        }
        ItemStack s = item();
        if (s == null) {
            return;
        }
        String particle = "iconcrack_" + Item.getIdFromItem(s.getItem()) + "_" + s.getItemDamage();
        for (int i = 0; i < 8; i++) {
            this.worldObj.spawnParticle(particle, this.posX, this.posY, this.posZ, 0.0D, 0.0D, 0.0D);
        }
    }
}
