package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityTrackerEntry;
import net.minecraft.entity.projectile.EntityArrow;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.EntityThrownTrident;
import com.futureold.entity.ai.AiMob;

/** Sends the mod's mobs on finer moves, and a thrown trident's first position. */
@Mixin(EntityTrackerEntry.class)
public abstract class MixinEntityTrackerEntry {

    @Shadow
    public Entity myEntity;

    @ModifyConstant(method = "sendLocationToAllClients", constant = @Constant(intValue = 4))
    private int futureold$finerSteps(int step) {
        return this.myEntity instanceof AiMob ? 1 : step;
    }

    @Redirect(
        method = "sendLocationToAllClients",
        at = @At(value = "CONSTANT", args = "classValue=net/minecraft/entity/projectile/EntityArrow"))
    private boolean futureold$firstPosition(Object entity, Class<?> type) {
        return entity instanceof EntityArrow || entity instanceof EntityThrownTrident;
    }
}
