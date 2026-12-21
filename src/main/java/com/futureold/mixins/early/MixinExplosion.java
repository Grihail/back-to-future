package com.futureold.mixins.early;

import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.world.Explosion;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.SulfurCubes;

/** Scales explosion knockback by the entity's explosion knockback resistance. */
@Mixin(Explosion.class)
public abstract class MixinExplosion {

    @Redirect(
        method = "doExplosionA",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/enchantment/EnchantmentProtection;func_92092_a(Lnet/minecraft/entity/Entity;D)D"))
    private double futureold$knockbackResistance(Entity entity, double knock) {
        return SulfurCubes.explosionKnockback(entity, EnchantmentProtection.func_92092_a(entity, knock));
    }
}
