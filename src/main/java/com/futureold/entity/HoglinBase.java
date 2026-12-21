package com.futureold.entity;

import java.util.Random;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;

/** Hoglin and zoglin attack: hit, then an adult throws the target. */
public interface HoglinBase {

    int ATTACK_ANIMATION_DURATION = 10;
    float PROBABILITY_OF_SPAWNING_AS_BABY = 0.2F;
    /** HoglinBase's ATTACK_KNOCKBACK attribute of both (1.7.10 has no such attribute). */
    double ATTACK_KNOCKBACK = 1.0D;

    int getAttackAnimationRemainingTicks();

    /** Mob.blockedByItem: its hit was stopped by the defender's shield. */
    void blockedByItem(EntityLivingBase defender);

    /** Hits the target as a mob, then throws it if adult. */
    static boolean hurtAndThrowTarget(EntityLivingBase body, EntityLivingBase target) {
        float attackDamage = (float) body.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getAttributeValue();
        float actualDamage;
        if (!body.isChild() && (int) attackDamage > 0) {
            actualDamage = attackDamage / 2.0F + body.worldObj.rand.nextInt((int) attackDamage);
        } else {
            actualDamage = attackDamage;
        }
        boolean wasHurt = target.attackEntityFrom(DamageSource.causeMobDamage(body), actualDamage);
        if (wasHurt) {
            // EnchantmentHelper.doPostAttackEffects
            EnchantmentHelper.func_151384_a(target, body);
            EnchantmentHelper.func_151385_b(body, target);
            body.setLastAttacker(target);
            if (!body.isChild()) {
                throwTarget(body, target);
            }
        }
        return wasHurt;
    }

    /** Knocks the target away and up, minus its knockback resistance. */
    static void throwTarget(EntityLivingBase body, EntityLivingBase target) {
        double effectiveKnockbackPower = ATTACK_KNOCKBACK - Armor.knockbackResistance(target);
        if (effectiveKnockbackPower <= 0.0D) {
            return;
        }
        double xd = target.posX - body.posX;
        double zd = target.posZ - body.posZ;
        Random random = body.worldObj.rand;
        float horizontalPushAngle = random.nextInt(21) - 10;
        double horizontalScale = effectiveKnockbackPower * (random.nextFloat() * 0.5F + 0.2F);
        double len = Math.sqrt(xd * xd + zd * zd);
        double nx = len < 1.0E-5D ? 0.0D : xd / len * horizontalScale;
        double nz = len < 1.0E-5D ? 0.0D : zd / len * horizontalScale;
        // Vec3.yRot
        float cos = MathHelper.cos(horizontalPushAngle);
        float sin = MathHelper.sin(horizontalPushAngle);
        double px = nx * cos + nz * sin;
        double pz = nz * cos - nx * sin;
        double verticalScale = effectiveKnockbackPower * random.nextFloat() * 0.5D;
        target.addVelocity(px, verticalScale, pz);
        target.velocityChanged = true;
    }
}
