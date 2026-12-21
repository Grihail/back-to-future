package com.futureold.entity;

import net.minecraft.entity.passive.EntityBat;

/** Bat fly and rest animation states, set each client tick and played by ModelBat26. */
public interface BatAnimations {

    AnimationState futureold$flyAnimationState();

    AnimationState futureold$restAnimationState();

    static BatAnimations of(EntityBat bat) {
        return (BatAnimations) bat;
    }
}
