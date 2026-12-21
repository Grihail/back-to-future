package com.futureold.mixins.early;

import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accessor for the last mob that hurt this entity and when. */
@Mixin(EntityLivingBase.class)
public interface AccessorEntityLivingBase {

    @Accessor("entityLivingToAttack")
    void futureold$setRevengeTarget(EntityLivingBase target);

    @Accessor("revengeTimer")
    int futureold$revengeTimer();

    @Accessor("revengeTimer")
    void futureold$setRevengeTimer(int time);
}
