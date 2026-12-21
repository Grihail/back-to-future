package com.futureold.entity;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.futureold.compat.Height;

import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

/** Dragon fireball: leaves a growing cloud of harming dragon's breath where it hits. */
public class EntityDragonFireball extends EntityFireball implements IEntityAdditionalSpawnData {

    public EntityDragonFireball(World world) {
        super(world);
        setSize(1.0F, 1.0F);
    }

    /** AbstractHurtingProjectile(type, owner, direction, level), from a place: no spread, a power of 0.1. */
    public EntityDragonFireball(World world, EntityLivingBase owner, double x, double y, double z, double dx, double dy,
        double dz) {
        super(world, x, y, z, dx, dy, dz);
        this.shootingEntity = owner;
    }

    public static void register(Object mod) {
        EntityRegistry.registerModEntity(EntityDragonFireball.class, "dragon_fireball", 12, mod, 64, 10, true);
    }

    /** AbstractHurtingProjectile.killIfTooHigh: more than 30 blocks above the world, it's gone. */
    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote && MathHelper.floor_double(this.posY) > Height.maxY(this.worldObj) + 30) {
            setDead();
            return;
        }
        super.onUpdate();
    }

    @Override
    protected void onImpact(MovingObjectPosition hit) {
        if (this.worldObj.isRemote) {
            return;
        }
        EntityAreaEffectCloud cloud = new EntityAreaEffectCloud(this.worldObj, this.posX, this.posY, this.posZ);
        if (this.shootingEntity != null) {
            cloud.setOwner(this.shootingEntity);
        }
        cloud.setDragonBreath();
        cloud.setRadius(3.0F);
        cloud.setDuration(600);
        cloud.setRadiusPerTick((7.0F - 3.0F) / 600);
        cloud.setPotionDurationScale(0.25F);
        cloud.addEffect(new PotionEffect(Potion.harm.id, 1, 1));
        for (Object o : this.worldObj
            .getEntitiesWithinAABB(EntityLivingBase.class, this.boundingBox.expand(4.0D, 2.0D, 4.0D))) {
            EntityLivingBase e = (EntityLivingBase) o;
            if (getDistanceSqToEntity(e) < 16.0D) {
                cloud.setPosition(e.posX, e.posY, e.posZ);
                break;
            }
        }
        this.worldObj.playAuxSFX(
            Potions.DRAGON_BREATH,
            MathHelper.floor_double(this.posX),
            MathHelper.floor_double(this.posY),
            MathHelper.floor_double(this.posZ),
            1);
        this.worldObj.spawnEntityInWorld(cloud);
        setDead();
    }

    /** Not a redirectable_projectile (26.3's isPickable): nothing hits it, not even the next fireball. */
    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public float getCollisionBorderSize() {
        return 0.0F;
    }

    /** shouldBurn: no fire on it. */
    @Override
    @SideOnly(Side.CLIENT)
    public boolean canRenderOnFire() {
        return false;
    }

    /** Its acceleration (1.7.10 sends a mod's entity's place and motion only). */
    @Override
    public void writeSpawnData(ByteBuf buf) {
        buf.writeDouble(this.accelerationX);
        buf.writeDouble(this.accelerationY);
        buf.writeDouble(this.accelerationZ);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        this.accelerationX = buf.readDouble();
        this.accelerationY = buf.readDouble();
        this.accelerationZ = buf.readDouble();
    }

}
