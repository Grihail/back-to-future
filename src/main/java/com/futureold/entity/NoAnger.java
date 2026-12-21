package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

import com.futureold.mixins.early.AccessorEntityLivingBase;

/** Damage that angers no one: puts back the hurt mob's last attacker and target. */
public final class NoAnger {

    private NoAnger() {}

    /** Hurts the target without making the source's entity its last attacker; whether it was hurt. */
    public static boolean hurt(Entity target, DamageSource source, float damage) {
        if (!(target instanceof EntityLivingBase)) {
            return target.attackEntityFrom(source, damage);
        }
        EntityLivingBase living = (EntityLivingBase) target;
        AccessorEntityLivingBase a = (AccessorEntityLivingBase) target;
        EntityLivingBase revenge = living.getAITarget();
        int revengeTimer = a.futureold$revengeTimer();
        Entity creatureTarget = target instanceof EntityCreature ? ((EntityCreature) target).getEntityToAttack() : null;
        boolean hurt = target.attackEntityFrom(source, damage);
        a.futureold$setRevengeTarget(revenge);
        a.futureold$setRevengeTimer(revengeTimer);
        if (target instanceof EntityCreature) {
            ((EntityCreature) target).setTarget(creatureTarget);
        }
        return hurt;
    }
}
