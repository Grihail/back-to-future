package com.futureold.mixins.early;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.util.DamageSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.entity.VanillaSounds;

/** 26.3 hurt and death sounds for vanilla mobs and players on the server, plus iron golem cracking. */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBaseSounds {

    @Unique
    private float futureold$healthBefore;

    @Shadow
    protected abstract String getHurtSound();

    @Shadow
    protected abstract String getDeathSound();

    @Shadow
    public abstract float getHealth();

    @Redirect(
        method = "attackEntityFrom",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getHurtSound()Ljava/lang/String;"))
    private String futureold$hurt(EntityLivingBase self, DamageSource source, float amount) {
        return VanillaSounds.hurt(self, getHurtSound(), source);
    }

    @Redirect(
        method = "attackEntityFrom",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getDeathSound()Ljava/lang/String;"))
    private String futureold$death(EntityLivingBase self, DamageSource source, float amount) {
        return VanillaSounds.death(self, getDeathSound());
    }

    @Inject(method = "attackEntityFrom", at = @At("HEAD"))
    private void futureold$before(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        this.futureold$healthBefore = getHealth();
    }

    @Inject(method = "attackEntityFrom", at = @At("RETURN"))
    private void futureold$cracked(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && ((Object) this).getClass() == EntityIronGolem.class) {
            VanillaSounds.golemHurt((EntityIronGolem) (Object) this, this.futureold$healthBefore);
        }
    }
}
