package com.futureold.mixins.early;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAILookAtVillager;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.util.AxisAlignedBB;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.EntityCopperGolem;
import com.futureold.entity.EntityTags;

/** Iron golem offers a poppy that lands on a nearby copper golem's antenna. */
@Mixin(EntityAILookAtVillager.class)
public abstract class MixinEntityAILookAtVillager {

    @Shadow
    private EntityIronGolem theGolem;
    @Shadow
    private EntityVillager theVillager;
    @Shadow
    private int lookTime;

    private EntityLivingBase futureold$entity;

    private AxisAlignedBB futureold$box() {
        return this.theGolem.boundingBox.expand(6.0D, 2.0D, 6.0D);
    }

    @Inject(method = "shouldExecute", at = @At("HEAD"), cancellable = true)
    private void futureold$canUse(CallbackInfoReturnable<Boolean> cir) {
        EntityIronGolem golem = this.theGolem;
        if (!golem.worldObj.isDaytime() || golem.getRNG()
            .nextInt(8000) != 0) {
            cir.setReturnValue(false);
            return;
        }
        EntityLivingBase nearest = null;
        double best = Double.MAX_VALUE;
        @SuppressWarnings("unchecked")
        List<EntityLivingBase> list = golem.worldObj.getEntitiesWithinAABB(EntityLivingBase.class, futureold$box());
        for (EntityLivingBase e : list) {
            // TargetingConditions.forNonCombat().range(6): alive, within 6, in its sight
            if (e == golem || !e.isEntityAlive() || !EntityTags.is(e, "candidate_for_iron_golem_gift")) {
                continue;
            }
            double d = golem.getDistanceSqToEntity(e);
            if (d > 36.0D || d >= best || !golem.getEntitySenses()
                .canSee(e)) {
                continue;
            }
            nearest = e;
            best = d;
        }
        this.futureold$entity = nearest;
        this.theVillager = nearest instanceof EntityVillager ? (EntityVillager) nearest : null;
        cir.setReturnValue(nearest != null);
    }

    @Inject(method = "updateTask", at = @At("HEAD"), cancellable = true)
    private void futureold$tick(CallbackInfo ci) {
        if (this.futureold$entity != null) {
            this.theGolem.getLookHelper()
                .setLookPositionWithEntity(this.futureold$entity, 30.0F, 30.0F);
        }
        this.lookTime--;
        ci.cancel();
    }

    @Inject(method = "resetTask", at = @At("HEAD"), cancellable = true)
    private void futureold$stop(CallbackInfo ci) {
        this.theGolem.setHoldingRose(false);
        EntityLivingBase e = this.futureold$entity;
        if (this.lookTime == 0 && e instanceof EntityCopperGolem
            && EntityTags.is(e, "accepts_iron_golem_gift")
            && ((EntityCopperGolem) e).acceptsGift()
            && futureold$box().intersectsWith(e.boundingBox)) {
            ((EntityCopperGolem) e).giveFlower();
        }
        this.futureold$entity = null;
        this.theVillager = null;
        ci.cancel();
    }
}
