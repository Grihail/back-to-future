package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.ItemMace;
import com.futureold.item.Maces;

/** Mob mace hits use the mace's damage source, bonus and hurtEnemy. */
@Mixin(EntityMob.class)
public abstract class MixinEntityMob {

    private static boolean futureold$mace(EntityLivingBase mob) {
        ItemStack held = mob.getHeldItem();
        return held != null && held.getItem() instanceof ItemMace;
    }

    @Redirect(
        method = "attackEntityAsMob",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/util/DamageSource;causeMobDamage(Lnet/minecraft/entity/EntityLivingBase;)Lnet/minecraft/util/DamageSource;"))
    private DamageSource futureold$maceSource(EntityLivingBase mob) {
        DamageSource own = futureold$mace(mob) ? Maces.attackSource(mob) : null;
        return own != null ? own : DamageSource.causeMobDamage(mob);
    }

    @ModifyArg(
        method = "attackEntityAsMob",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;attackEntityFrom(Lnet/minecraft/util/DamageSource;F)Z"),
        index = 1)
    private float futureold$maceBonus(float damage) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        return futureold$mace(self) ? damage + Maces.attackDamageBonus(self.getHeldItem(), self) : damage;
    }

    @Inject(
        method = "attackEntityAsMob",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/enchantment/EnchantmentHelper;func_151385_b(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;)V"))
    private void futureold$maceHurtEnemy(Entity target, CallbackInfoReturnable<Boolean> cir) {
        EntityLivingBase self = (EntityLivingBase) (Object) this;
        if (target instanceof EntityLivingBase && futureold$mace(self)) {
            Maces.hurtEnemy((EntityLivingBase) target, self);
        }
    }
}
