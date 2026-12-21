package com.futureold.mixins.early;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntitySpider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.EntityArmadillo;
import com.futureold.entity.Leashes;

/** Elastic lead for happy ghasts, and spiders flee armadillos instead of running their old AI. */
@Mixin(EntityCreature.class)
public abstract class MixinEntityCreature {

    @Inject(
        method = "updateLeashedState",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLiving;updateLeashedState()V",
            shift = At.Shift.AFTER),
        cancellable = true)
    private void futureold$elasticLead(CallbackInfo ci) {
        if (this instanceof Leashes.Elastic) {
            Leashes.tickElastic((EntityLiving) (Object) this);
            ci.cancel();
        }
    }

    @Inject(method = "updateEntityActionState", at = @At("HEAD"), cancellable = true)
    private void futureold$avoidArmadillos(CallbackInfo ci) {
        if ((Object) this instanceof EntitySpider && EntityArmadillo.SpiderAvoid.tick((EntitySpider) (Object) this)) {
            ci.cancel();
        }
    }
}
