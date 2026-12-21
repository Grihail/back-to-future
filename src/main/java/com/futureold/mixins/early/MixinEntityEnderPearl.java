package com.futureold.mixins.early;

import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.util.MovingObjectPosition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.Endermites;

/** Ender pearl may spawn an endermite where the thrower stood; teleport sound plays where it landed. */
@Mixin(EntityEnderPearl.class)
public abstract class MixinEntityEnderPearl {

    @Inject(
        method = "onImpact",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;setPositionAndUpdate(DDD)V"))
    private void futureold$endermite(MovingObjectPosition hit, CallbackInfo ci) {
        EntityThrowable pearl = (EntityThrowable) (Object) this;
        Endermites.fromPearl(
            pearl.worldObj,
            pearl.getThrower(),
            ((AccessorWorld) pearl.worldObj).futureold$spawnHostileMobs());
    }

    @Inject(
        method = "onImpact",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;setPositionAndUpdate(DDD)V",
            shift = At.Shift.AFTER))
    private void futureold$teleport(MovingObjectPosition hit, CallbackInfo ci) {
        EntityThrowable pearl = (EntityThrowable) (Object) this;
        pearl.worldObj.playSoundEffect(pearl.posX, pearl.posY, pearl.posZ,
            com.futureold.FutureOld.MOD_ID + ":entity.player.teleport", 1.0F, 1.0F);
    }
}
