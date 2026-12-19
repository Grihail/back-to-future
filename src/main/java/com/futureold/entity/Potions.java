package com.futureold.entity;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFire;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.monster.EntitySnowman;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Facing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.futureold.block.BlockCampfire;
import com.futureold.block.BlockCandle;

/**
 * Thrown potions as 26.3's AbstractThrownPotion, for vanilla's splash potion (MixinEntityPotion) and the lingering one
 * (EntityLingeringPotion): thrown as 26.3 throws them (Projectile.shootFromRotation, with the thrower's movement); on
 * a hit, water puts out fire, candles and campfires around the face it hit and those on fire near it, and hurts the
 * water sensitive; a splash potion gives its effects by how near each one's box is, a lingering one leaves its cloud;
 * then its particles and sound (the mod's level events, drawn by the client's MixinRenderGlobal).
 */
public final class Potions {

    /** The mod's level events (1.7.10's playAuxSFX), as 26.3's 2002, 2007, 2006 and 2017. */
    public static final int SPLASH = 3002;
    public static final int INSTANT_SPLASH = 3007;
    public static final int DRAGON_BREATH = 3006;
    public static final int TELEPORT = 3017;
    /** 26.3's 2016: a shulker's teleport (the particles from the old place to the new, within 8). */
    public static final int SHULKER_TELEPORT = 3016;
    /** PotionContents.BASE_POTION_COLOR (water's). */
    public static final int WATER_COLOR = 0x385DC6;
    /** 1.7.10's splash bit. */
    private static final int SPLASH_BIT = 16384;

    private Potions() {}

    /** Water (the potion douses_fire, extinguishes_entities, hurts_water_sensitive_entities): no bits but its kind. */
    public static boolean isWater(int damage) {
        return (damage & ~SPLASH_BIT) == 0;
    }

    /** LivingEntity.isSensitiveToWater: endermen, blazes, snow golems, striders. */
    public static boolean waterSensitive(EntityLivingBase e) {
        return e instanceof EntityEnderman || e instanceof EntityBlaze
            || e instanceof EntitySnowman
            || e instanceof EntityStrider;
    }

    /** isAffectedByPotions: alive, and not an armor stand. */
    public static boolean affectedByPotions(EntityLivingBase e) {
        return !e.isDead && e.getHealth() > 0.0F && !(e instanceof EntityArmorStand);
    }

    /**
     * ThrowablePotionItem.use: from its thrower's eyes (ThrowableItemProjectile's place), Projectile.shootFromRotation
     * with -20 to its pitch, a power of 0.5 and an uncertainty of 1, plus the thrower's movement.
     */
    public static void shoot(EntityThrowable e, EntityLivingBase owner) {
        e.setPosition(owner.posX, owner.posY + owner.getEyeHeight() - 0.1D, owner.posZ);
        float d = (float) Math.PI / 180.0F;
        float xRot = owner.rotationPitch;
        float yRot = owner.rotationYaw;
        double xd = -MathHelper.sin(yRot * d) * MathHelper.cos(xRot * d);
        double yd = -MathHelper.sin((xRot - 20.0F) * d);
        double zd = MathHelper.cos(yRot * d) * MathHelper.cos(xRot * d);
        double len = Math.sqrt(xd * xd + yd * yd + zd * zd);
        double spread = 0.0172275D;
        xd = (xd / len + spread * (e.worldObj.rand.nextDouble() - e.worldObj.rand.nextDouble())) * 0.5D;
        yd = (yd / len + spread * (e.worldObj.rand.nextDouble() - e.worldObj.rand.nextDouble())) * 0.5D;
        zd = (zd / len + spread * (e.worldObj.rand.nextDouble() - e.worldObj.rand.nextDouble())) * 0.5D;
        e.motionX = xd + (owner.posX - owner.prevPosX);
        e.motionY = yd + (owner.onGround ? 0.0D : owner.posY - owner.prevPosY);
        e.motionZ = zd + (owner.posZ - owner.prevPosZ);
        float h = MathHelper.sqrt_double(xd * xd + zd * zd);
        e.prevRotationYaw = e.rotationYaw = (float) (Math.atan2(xd, zd) * 180.0D / Math.PI);
        e.prevRotationPitch = e.rotationPitch = (float) (Math.atan2(yd, h) * 180.0D / Math.PI);
    }

    /**
     * AbstractThrownPotion.onHit (onHitBlock first), with onHitAsPotion of a splash or a lingering potion (its stack:
     * its own effects, if it has them, else its damage's).
     */
    public static void impact(EntityPotion potion, MovingObjectPosition hit, ItemStack stack, boolean lingering) {
        World world = potion.worldObj;
        if (world.isRemote) {
            return;
        }
        int damage = potion.getPotionDamage();
        boolean water = isWater(damage);
        if (hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && water) {
            int side = hit.sideHit;
            int x = hit.blockX + Facing.offsetsXForSide[side];
            int y = hit.blockY + Facing.offsetsYForSide[side];
            int z = hit.blockZ + Facing.offsetsZForSide[side];
            douseFire(world, x, y, z, potion);
            douseFire(
                world,
                x - Facing.offsetsXForSide[side],
                y - Facing.offsetsYForSide[side],
                z - Facing.offsetsZForSide[side],
                potion);
            for (int s = 2; s < 6; s++) {
                douseFire(world, x + Facing.offsetsXForSide[s], y, z + Facing.offsetsZForSide[s], potion);
            }
        }
        AxisAlignedBB around = potion.boundingBox.expand(4.0D, 2.0D, 4.0D);
        if (water) {
            for (Object o : world.getEntitiesWithinAABB(EntityLivingBase.class, around)) {
                EntityLivingBase e = (EntityLivingBase) o;
                boolean sensitive = waterSensitive(e);
                if ((sensitive || e.isBurning()) && potion.getDistanceSqToEntity(e) < 16.0D) {
                    if (sensitive) {
                        e.attackEntityFrom(DamageSource.causeIndirectMagicDamage(potion, potion.getThrower()), 1.0F);
                    }
                    if (e.isBurning() && e.isEntityAlive()) {
                        e.extinguish();
                    }
                }
            }
            // rehydrates_axolotls: water
            for (Object o : world.getEntitiesWithinAABB(EntityAxolotl.class, around)) {
                ((EntityAxolotl) o).rehydrate();
            }
        }
        List<?> effects = stack != null ? Items.potionitem.getEffects(stack) : Items.potionitem.getEffects(damage);
        if (effects != null && !effects.isEmpty()) {
            if (lingering) {
                cloud(
                    potion,
                    hit,
                    damage,
                    stack != null && stack.hasTagCompound()
                        && stack.getTagCompound()
                            .hasKey("CustomPotionEffects") ? effects : null);
            } else {
                splash(potion, hit, effects);
            }
        }
        // ItemPotion.getColorFromDamage/isEffectInstant are client-only: their bodies, from common methods
        List<PotionEffect> byDamage = Items.potionitem.getEffects(damage);
        int color = net.minecraft.potion.PotionHelper.calcPotionLiquidColor(byDamage) & 0xFFFFFF;
        boolean instant = false;
        if (byDamage != null) {
            for (PotionEffect e : byDamage) {
                instant |= Potion.potionTypes[e.getPotionID()].isInstant();
            }
        }
        world.playAuxSFX(
            instant ? INSTANT_SPLASH : SPLASH,
            MathHelper.floor_double(potion.posX),
            MathHelper.floor_double(potion.posY),
            MathHelper.floor_double(potion.posZ),
            color);
        potion.setDead();
    }

    /** ThrownSplashPotion.onHitAsPotion: each one whose box is within 4 of the potion's at its hit, by that. */
    private static void splash(EntityPotion potion, MovingObjectPosition hit, List<?> effects) {
        AxisAlignedBB box = potion.boundingBox.getOffsetBoundingBox(
            hit.hitVec.xCoord - potion.posX,
            hit.hitVec.yCoord - potion.posY,
            hit.hitVec.zCoord - potion.posZ);
        // ProjectileUtil.computeMargin
        double margin = Math.max(0.0F, Math.min(0.3F, (potion.ticksExisted - 2) / 20.0F));
        for (Object o : potion.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, box.expand(4.0D, 2.0D, 4.0D))) {
            EntityLivingBase e = (EntityLivingBase) o;
            if (!affectedByPotions(e)) {
                continue;
            }
            double dist = distanceSq(box, e.boundingBox.expand(margin, margin, margin));
            if (dist >= 16.0D) {
                continue;
            }
            double scale = 1.0D - Math.sqrt(dist) / 4.0D;
            for (Object eo : effects) {
                PotionEffect effect = (PotionEffect) eo;
                Potion p = Potion.potionTypes[effect.getPotionID()];
                if (p.isInstant()) {
                    p.affectEntity(potion.getThrower(), e, effect.getAmplifier(), scale);
                } else {
                    int duration = effect.getDuration() == 0 ? 0 : (int) (scale * effect.getDuration() + 0.5D);
                    if (duration > 20) {
                        e.addPotionEffect(new PotionEffect(p.id, duration, effect.getAmplifier()));
                    }
                }
            }
        }
    }

    /** AABB.distanceToSqr of two boxes: of the gaps between them along each axis. */
    private static double distanceSq(AxisAlignedBB a, AxisAlignedBB b) {
        double dx = Math.max(Math.max(a.minX - b.maxX, b.minX - a.maxX), 0.0D);
        double dy = Math.max(Math.max(a.minY - b.maxY, b.minY - a.maxY), 0.0D);
        double dz = Math.max(Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ), 0.0D);
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * ThrownLingeringPotion.onHitAsPotion: a cloud of radius 3 for 30 s, 10 ticks to wait, of a quarter of its time.
     */
    private static void cloud(EntityPotion potion, MovingObjectPosition hit, int damage, List<?> custom) {
        Entity at = hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY ? hit.entityHit : potion;
        EntityAreaEffectCloud cloud = new EntityAreaEffectCloud(potion.worldObj, at.posX, at.posY, at.posZ);
        if (potion.getThrower() != null) {
            cloud.setOwner(potion.getThrower());
        }
        cloud.setRadius(3.0F);
        cloud.setRadiusOnUse(-0.5F);
        cloud.setDuration(600);
        cloud.setWaitTime(10);
        cloud.setRadiusPerTick(-3.0F / 600);
        if (custom != null) {
            for (Object e : custom) {
                cloud.addEffect((PotionEffect) e);
            }
        } else {
            cloud.setPotion(damage);
        }
        cloud.setPotionDurationScale(com.futureold.item.ItemLingeringPotion.DURATION_SCALE);
        potion.worldObj.spawnEntityInWorld(cloud);
    }

    /** douseFire: fire goes, a lit candle or campfire is put out. */
    private static void douseFire(World world, int x, int y, int z, EntityPotion potion) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockFire) {
            world.setBlockToAir(x, y, z);
        } else if (!BlockCandle.extinguishAt(world, x, y, z)) {
            BlockCampfire.douseAt(world, x, y, z, potion.getThrower());
        }
    }

}
