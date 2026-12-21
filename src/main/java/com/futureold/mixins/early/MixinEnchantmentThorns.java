package com.futureold.mixins.early;

import net.minecraft.enchantment.EnchantmentThorns;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Empties 1.7.10's Thorns hook; Thorns runs per armor piece in item/VanillaEnchantments. */
@Mixin(EnchantmentThorns.class)
public abstract class MixinEnchantmentThorns {

    @Inject(method = "func_151367_b", at = @At("HEAD"), cancellable = true)
    private void futureold$byPiece(EntityLivingBase victim, Entity attacker, int level, CallbackInfo ci) {
        ci.cancel();
    }
}
