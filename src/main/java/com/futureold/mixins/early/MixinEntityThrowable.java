package com.futureold.mixins.early;

import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.util.MovingObjectPosition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.block.BlockTarget;

/** Thrown things and fireballs notify the target they hit, get deflected by breezes, and catch fire. */
@Mixin(EntityThrowable.class)
public abstract class MixinEntityThrowable {

    @Shadow
    protected abstract void onImpact(MovingObjectPosition hit);

    @Redirect(
        method = "onUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/projectile/EntityThrowable;onImpact(Lnet/minecraft/util/MovingObjectPosition;)V"))
    private void futureold$target(EntityThrowable self, MovingObjectPosition hit) {
        if (hit.entityHit != null && com.futureold.entity.WindCharges.deflected(self, hit.entityHit)) {
            return;
        }
        BlockTarget.projectileHit(self, hit);
        onImpact(hit);
    }

    @Inject(method = "onUpdate", at = @At("TAIL"))
    private void futureold$fire(CallbackInfo ci) {
        com.futureold.entity.ProjectileFire.tick((EntityThrowable) (Object) this);
    }
}
