package com.futureold.mixins.early;

import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.PotionEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.BlockMilk;
import com.futureold.block.BlockScaffolding;
import com.futureold.entity.Elytra;
import com.futureold.entity.Levitation;

/** Living entity tweaks: air in milk, levitation, climbing like 26.3, effect immunities, ice ball knockback. */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBase {

    @Shadow
    protected boolean isJumping;

    /** Step height 0.6 for every living entity, as in 26.3; entities that set their own keep it. */
    @Inject(method = "<init>", at = @At("TAIL"))
    private void futureold$stepHeight(CallbackInfo ci) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (self.stepHeight == 0.5F) {
            self.stepHeight = 0.6F;
        }
    }

    /** No Wither for wither skeletons, no freezing for immune_to_freezing. */
    @Inject(method = "isPotionApplicable", at = @At("HEAD"), cancellable = true)
    private void futureold$immune(PotionEffect effect, CallbackInfoReturnable<Boolean> cir) {
        if (com.futureold.entity.VanillaEffects.immune((EntityLivingBase) (Object) this, effect)
            || com.futureold.entity.Freezing.immuneTo((EntityLivingBase) (Object) this, effect)) {
            cir.setReturnValue(false);
        }
    }

    @Redirect(
        method = "moveEntityWithHeading",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;isSneaking()Z"))
    private boolean futureold$sneakOnClimbable(EntityLivingBase self) {
        return self.isSneaking() && !BlockScaffolding.isIn(self);
    }

    @Inject(
        method = "moveEntityWithHeading",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;moveEntity(DDD)V",
            ordinal = 2,
            shift = At.Shift.AFTER))
    private void futureold$jumpClimb(float strafe, float forward, CallbackInfo ci) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (this.isJumping && !self.isCollidedHorizontally && self.isOnLadder()) {
            self.motionY = 0.2D;
        }
    }

    /** 26.3 eye heights of chickens, piglets, cows, sheep and villagers. */
    @Inject(method = "getEyeHeight", at = @At("HEAD"), cancellable = true)
    private void futureold$eyeHeight(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof net.minecraft.entity.passive.EntityChicken) {
            cir.setReturnValue(
                com.futureold.entity.Chickens.eyeHeight((net.minecraft.entity.passive.EntityChicken) (Object) this));
        } else if ((Object) this instanceof net.minecraft.entity.passive.EntityPig) {
            cir.setReturnValue(
                com.futureold.entity.Pigs.eyeHeight((net.minecraft.entity.passive.EntityPig) (Object) this));
        } else if ((Object) this instanceof net.minecraft.entity.passive.EntityCow) {
            // a cow's and a mooshroom's 1.3, their calf's 0.69 (entity/Cows)
            cir.setReturnValue(
                com.futureold.entity.Cows.eyeHeight((net.minecraft.entity.passive.EntityCow) (Object) this));
        } else if ((Object) this instanceof net.minecraft.entity.passive.EntitySheep) {
            cir.setReturnValue(
                com.futureold.entity.Sheeps.eyeHeight((net.minecraft.entity.passive.EntitySheep) (Object) this));
        } else if ((Object) this instanceof net.minecraft.entity.passive.EntityVillager) {
            // the villager's 1.62, its baby's 0.63, asleep 0.2
            cir.setReturnValue(
                com.futureold.entity.Villagers.isSleeping((net.minecraft.entity.Entity) (Object) this) ? 0.2F
                    : ((net.minecraft.entity.passive.EntityVillager) (Object) this).isChild() ? 0.63F : 1.62F);
        }
    }


    /** Dismount spot: beside a boat or camel, on top of a happy ghast. */
    @Inject(method = "dismountEntity", at = @At("HEAD"), cancellable = true)
    private void futureold$boatDismount(net.minecraft.entity.Entity vehicle, CallbackInfo ci) {
        if (vehicle instanceof com.futureold.entity.EntityBoatSeat) {
            vehicle = ((com.futureold.entity.EntityBoatSeat) vehicle).vehicle();
        }
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (vehicle instanceof com.futureold.entity.EntityModBoat) {
            double[] at = ((com.futureold.entity.EntityModBoat) vehicle).dismountLocation(self);
            self.setPositionAndUpdate(at[0], at[1], at[2]);
            ci.cancel();
        } else if (vehicle instanceof com.futureold.entity.EntityCamel) {
            double[] at = ((com.futureold.entity.EntityCamel) vehicle).dismountLocation(self);
            self.setPositionAndUpdate(at[0], at[1], at[2]);
            ci.cancel();
        } else if (vehicle instanceof com.futureold.entity.EntityStrider) {
            double[] at = ((com.futureold.entity.EntityStrider) vehicle).dismountLocation(self);
            self.setPositionAndUpdate(at[0], at[1], at[2]);
            ci.cancel();
        } else if (vehicle instanceof com.futureold.entity.EntityHappyGhast) {
            double[] at = ((com.futureold.entity.EntityHappyGhast) vehicle).dismountLocation();
            self.setPositionAndUpdate(at[0], at[1], at[2]);
            ci.cancel();
        }
    }

    @Inject(method = "onLivingUpdate", at = @At("HEAD"))
    private void futureold$levitationFall(CallbackInfo ci) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        // LivingEntity.aiStep: slow falling's too
        if (Levitation.of(self) != null || com.futureold.entity.PotionEffects26.slowFalling(self)) {
            self.fallDistance = 0.0F;
        }
    }

    /** triggerOnDeathMobEffects(KILLED): the dying is over (entity/PotionEffects26). */
    @Inject(
        method = "onDeathUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;setDead()V"))
    private void futureold$killedEffects(CallbackInfo ci) {
        com.futureold.entity.PotionEffects26.onKilled((EntityLivingBase) (Object) this);
    }

    /** The own player gliding on elytra moves by 26.3's travelFallFlying (entity/Elytra). */
    @Inject(method = "moveEntityWithHeading", at = @At("HEAD"), cancellable = true)
    private void futureold$glide(float strafe, float forward, CallbackInfo ci) {
        if (Elytra.travel((EntityLivingBase) (Object) this)) {
            ci.cancel();
        }
    }

    /** travelInWater's push of the input: Depth Strider (entity/WaterMovement). */
    @org.spongepowered.asm.mixin.injection.ModifyArg(
        method = "moveEntityWithHeading",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;moveFlying(FFF)V", ordinal = 0),
        index = 2)
    private float futureold$waterSpeed(float speed) {
        return com.futureold.entity.WaterMovement.speed((EntityLivingBase) (Object) this, speed);
    }

    /** travelInWater's sideways drag: Depth Strider, dolphin's grace (entity/WaterMovement); x, then z. */
    @ModifyConstant(method = "moveEntityWithHeading", constant = @Constant(doubleValue = 0.800000011920929D, ordinal = 0))
    private double futureold$waterDragX(double drag) {
        return com.futureold.entity.WaterMovement.slowDown((EntityLivingBase) (Object) this, drag);
    }

    @ModifyConstant(method = "moveEntityWithHeading", constant = @Constant(doubleValue = 0.800000011920929D, ordinal = 2))
    private double futureold$waterDragZ(double drag) {
        return com.futureold.entity.WaterMovement.slowDown((EntityLivingBase) (Object) this, drag);
    }

    @ModifyConstant(method = "moveEntityWithHeading", constant = @Constant(doubleValue = 0.08D))
    private double futureold$levitation(double gravity) {
        return Levitation.gravity((EntityLivingBase) (Object) this, gravity);
    }

    @Inject(method = "onNewPotionEffect", at = @At("TAIL"))
    private void futureold$levitationOn(PotionEffect effect, CallbackInfo ci) {
        Levitation.sync((EntityLivingBase) (Object) this, effect, true);
        // MobEffect.onEffectAdded: the omens' sounds
        com.futureold.entity.Omens.onAdded((EntityLivingBase) (Object) this, effect);
    }

    @Inject(method = "onChangedPotionEffect", at = @At("TAIL"))
    private void futureold$levitationChanged(PotionEffect effect, boolean attributes, CallbackInfo ci) {
        Levitation.sync((EntityLivingBase) (Object) this, effect, true);
    }

    @Inject(method = "onFinishedPotionEffect", at = @At("TAIL"))
    private void futureold$levitationOff(PotionEffect effect, CallbackInfo ci) {
        Levitation.sync((EntityLivingBase) (Object) this, effect, false);
    }

    @Redirect(
        method = "onEntityUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;isInsideOfMaterial(Lnet/minecraft/block/material/Material;)Z"))
    private boolean futureold$underMilk(EntityLivingBase self, Material material) {
        if (material != Material.water) {
            return self.isInsideOfMaterial(material);
        }
        if (com.futureold.entity.EntityModBoat.eyesInDryBoat(self)
            || !self.isInsideOfMaterial(material) && !BlockMilk.eyesIn(self)
            || com.futureold.block.WaterEvents.breathes(self)) {
            return false;
        }
        // Who can't drown still refills air under water, but only with the breath of the nautilus
        if (self.getAir() < 300) {
            boolean breathing = self.isPotionActive(net.minecraft.potion.Potion.waterBreathing);
            boolean safe = breathing || self.canBreatheUnderwater()
                || self instanceof net.minecraft.entity.player.EntityPlayer
                    && ((net.minecraft.entity.player.EntityPlayer) self).capabilities.disableDamage;
            if (safe && (breathing || com.futureold.entity.ConduitPower.has(self)
                || !com.futureold.entity.BreathOfTheNautilus.has(self))) {
                self.setAir(Math.min(self.getAir() + 4, 300));
            }
        }
        return true;
    }

    /** Out of water (and in a bubble column) air comes back by 4 a tick; a mob with more than 300 keeps it. */
    @ModifyArg(
        method = "onEntityUpdate",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;setAir(I)V", ordinal = 2))
    private int futureold$airBack(int full) {
        int air = ((EntityLivingBase) (Object) this).getAir();
        return Math.max(air, Math.min(air + 4, full));
    }

    /** 26.3's armor for mobs (entity/Armor); players' is Forge's ApplyArmor (MixinArmorProperties). */
    /** Breath of the nautilus and conduit power keep air from running out; conduit power refills it. */
    @Inject(method = "decreaseAirSupply", at = @At("HEAD"), cancellable = true)
    private void futureold$nautilusBreath(int air,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (com.futureold.entity.ConduitPower.has(self)) {
            cir.setReturnValue(Math.min(air + 4, 300));
        } else if (com.futureold.entity.BreathOfTheNautilus.has(self)) {
            cir.setReturnValue(air);
        }
    }

    /** Conduit power speeds the arm swing like haste, by the greater level of the two. */
    @Inject(method = "getArmSwingAnimationEnd", at = @At("HEAD"), cancellable = true)
    private void futureold$conduitSwing(
        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (com.futureold.entity.ConduitPower.has(self)) {
            cir.setReturnValue(6 - (1 + com.futureold.entity.ConduitPower.digSpeedAmplification(self)));
        }
    }

    @Inject(method = "applyArmorCalculations", at = @At("HEAD"), cancellable = true)
    private void futureold$armor(net.minecraft.util.DamageSource source, float damage,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(com.futureold.entity.Armor.absorbMob((EntityLivingBase) (Object) this, source, damage));
    }

    /** A totem in a hand saves a dying entity before the death sound. */
    @Inject(
        method = "attackEntityFrom",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getHealth()F", ordinal = 2),
        cancellable = true)
    private void futureold$totem(net.minecraft.util.DamageSource source, float amount,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (self.getHealth() <= 0.0F && com.futureold.item.ItemTotem.checkDeathProtection(self, source)) {
            cir.setReturnValue(true);
        }
    }

    /** Knockback resistance scales the push instead of 1.7.10's chance of none. */
    @Inject(method = "knockBack", at = @At("HEAD"), cancellable = true)
    private void futureold$knockback(net.minecraft.entity.Entity attacker, float unused, double x, double z,
        CallbackInfo ci) {
        ci.cancel();
        // Projectile.calculateHorizontalHurtKnockbackDirection: an ice ball's hit, the way it flew
        double[] way = com.futureold.entity.EntityIceBall.knockbackWay();
        if (way != null) {
            x = -way[0];
            z = -way[1];
        }
        com.futureold.entity.Armor.knockback((EntityLivingBase) (Object) this, 0.4D, x, z);
    }
}
