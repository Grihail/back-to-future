package com.futureold.entity;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/** Fall damage for falls the mod deals itself; mobs may take less or none. */
public interface FallDamage {

    /** How much less a fall hurts it. */
    int fallDamageReduction();

    /** calculateFallDamage: (the distance less 3) times the multiplier, rounded up, less the entity's reduction. */
    static int calculate(Entity e, float fallDistance, float damageModifier) {
        if (EntityTags.is(e, "fall_damage_immune")) {
            return 0;
        }
        int damage = MathHelper.ceiling_float_int((fallDistance - 3.0F) * damageModifier);
        return e instanceof FallDamage ? damage - ((FallDamage) e).fallDamageReduction() : damage;
    }
}
