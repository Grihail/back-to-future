package com.futureold.entity.ai.brain;

import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.futureold.entity.Armor;

/** Charges at its target, hits and knocks back the first living thing it meets, then cools down. */
public class ChargeAttack<E extends EntityCreature> extends Behavior<E> {

    private final int timeBetweenAttacks;
    private final Predicate<EntityLivingBase> chargeTargeting;
    private final float speed;
    private final float knockbackForce;
    private final double maxTargetDetectionDistance;
    private final double maxChargeDistance;
    private final String chargeSound;
    private Vec3 chargeVelocityVector = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
    private Vec3 startPosition = Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);

    /** chargeTargeting: TargetingConditions.forCombat (in sight) and its selector, of the mob that charges. */
    public ChargeAttack(int timeBetweenAttacks, Predicate<EntityLivingBase> chargeTargeting, float speed,
        float knockbackForce, double maxChargeDistance, double maxTargetDetectionDistance, String chargeSound) {
        super(
            Behaviors
                .mem(Memory.CHARGE_COOLDOWN_TICKS, Memory.Status.VALUE_ABSENT, Memory.ATTACK_TARGET, Memory.Status.VALUE_PRESENT));
        this.timeBetweenAttacks = timeBetweenAttacks;
        this.chargeTargeting = chargeTargeting;
        this.speed = speed;
        this.knockbackForce = knockbackForce;
        this.maxChargeDistance = maxChargeDistance;
        this.maxTargetDetectionDistance = maxTargetDetectionDistance;
        this.chargeSound = chargeSound;
    }

    @Override
    protected boolean checkExtraStartConditions(World level, E body) {
        return Brain.of(body)
            .hasMemoryValue(Memory.ATTACK_TARGET);
    }

    @Override
    protected boolean canStillUse(World level, E body, long timestamp) {
        Brain<?> brain = Brain.of(body);
        Optional<EntityLivingBase> candidate = brain.getMemory(Memory.ATTACK_TARGET);
        if (!candidate.isPresent()) {
            return false;
        }
        EntityLivingBase target = candidate.get();
        if (body instanceof EntityTameable && ((EntityTameable) body).isTamed()) {
            return false;
        }
        double sx = body.posX - this.startPosition.xCoord;
        double sy = body.posY - this.startPosition.yCoord;
        double sz = body.posZ - this.startPosition.zCoord;
        if (sx * sx + sy * sy + sz * sz >= this.maxChargeDistance * this.maxChargeDistance) {
            return false;
        }
        double tx = target.posX - body.posX;
        double ty = target.posY - body.posY;
        double tz = target.posZ - body.posZ;
        if (tx * tx + ty * ty + tz * tz >= this.maxTargetDetectionDistance * this.maxTargetDetectionDistance) {
            return false;
        }
        return body.canEntityBeSeen(target) && !brain.hasMemoryValue(Memory.CHARGE_COOLDOWN_TICKS);
    }

    @Override
    protected void start(World level, E body, long timestamp) {
        this.startPosition = Vec3.createVectorHelper(body.posX, body.posY, body.posZ);
        EntityLivingBase target = Brain.of(body)
            .getMemory(Memory.ATTACK_TARGET)
            .get();
        Vec3 direction = Vec3
            .createVectorHelper(target.posX - body.posX, target.posY - body.posY, target.posZ - body.posZ)
            .normalize();
        this.chargeVelocityVector = Vec3.createVectorHelper(
            direction.xCoord * this.speed,
            direction.yCoord * this.speed,
            direction.zCoord * this.speed);
        if (canStillUse(level, body, timestamp)) {
            body.playSound(this.chargeSound, 1.0F, 1.0F);
        }
    }

    @Override
    protected void tick(World level, E body, long timestamp) {
        Optional<EntityLivingBase> candidate = Brain.of(body)
            .getMemory(Memory.ATTACK_TARGET);
        if (!candidate.isPresent()) {
            return;
        }
        EntityLivingBase target = candidate.get();
        body.faceEntity(target, 360.0F, 360.0F);
        body.motionX = this.chargeVelocityVector.xCoord;
        body.motionY = this.chargeVelocityVector.yCoord;
        body.motionZ = this.chargeVelocityVector.zCoord;
        EntityLivingBase hit = null;
        for (Object o : level.getEntitiesWithinAABB(EntityLivingBase.class, body.boundingBox)) {
            EntityLivingBase e = (EntityLivingBase) o;
            if (e != body && this.chargeTargeting.test(e)) {
                hit = e;
                break;
            }
        }
        if (hit == null) {
            return;
        }
        if (body.riddenByEntity == hit) {
            return;
        }
        float damage = (float) body.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getAttributeValue();
        hit.attackEntityFrom(DamageSource.causeMobDamage(body), damage);
        dealKnockBack(body, hit);
        stop(level, body, timestamp);
    }

    /** dealKnockBack with causeExtraKnockback: along its facing; its own motion slowed to 0.6 sideways. */
    private void dealKnockBack(E body, EntityLivingBase target) {
        PotionEffect fast = body.getActivePotionEffect(Potion.moveSpeed);
        PotionEffect slow = body.getActivePotionEffect(Potion.moveSlowdown);
        int speedLevel = fast != null ? fast.getAmplifier() + 1 : 0;
        int slowLevel = slow != null ? slow.getAmplifier() + 1 : 0;
        float speedBoostPower = 0.25F * (speedLevel - slowLevel);
        double moveSpeed = body.getEntityAttribute(SharedMonsterAttributes.movementSpeed)
            .getAttributeValue();
        float speedFactor = MathHelper.clamp_float(this.speed * (float) moveSpeed, 0.2F, 2.0F) + speedBoostPower;
        float knockback = speedFactor * this.knockbackForce;
        if (knockback > 0.0F) {
            float yaw = body.rotationYaw * (float) (Math.PI / 180.0D);
            Armor.knockback(target, knockback, MathHelper.sin(yaw), -MathHelper.cos(yaw));
            target.velocityChanged = true;
            body.motionX *= 0.6D;
            body.motionZ *= 0.6D;
        }
    }

    @Override
    protected void stop(World level, E body, long timestamp) {
        Brain<?> brain = Brain.of(body);
        brain.setMemory(Memory.CHARGE_COOLDOWN_TICKS, this.timeBetweenAttacks);
        brain.eraseMemory(Memory.ATTACK_TARGET);
    }
}
