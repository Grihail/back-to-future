package com.futureold.mixins.early;

import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.VanillaEnchantments;

/** Fire and Blast Protection add up across all pieces instead of using only the best one. */
@Mixin(EnchantmentProtection.class)
public abstract class MixinEnchantmentProtection {

    @Inject(method = "getFireTimeForEntity", at = @At("HEAD"), cancellable = true)
    private static void futureold$burningTime(Entity e, int ticks, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(VanillaEnchantments.burningTicks(e, ticks));
    }

    @Inject(method = "func_92092_a", at = @At("HEAD"), cancellable = true)
    private static void futureold$explosionKnockback(Entity e, double knockback, CallbackInfoReturnable<Double> cir) {
        cir.setReturnValue(VanillaEnchantments.explosionKnockback(e, knockback));
    }
}
