package com.futureold.mixins.early;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityFishHook;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.PotionEffects26;

/** Fishing loot counts the angler's luck as extra Luck of the Sea levels. */
@Mixin(EntityFishHook.class)
public abstract class MixinEntityFishHook {

    @Redirect(
        method = "func_146033_f",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/enchantment/EnchantmentHelper;func_151386_g(Lnet/minecraft/entity/EntityLivingBase;)I"))
    private int futureold$luck(EntityLivingBase angler) {
        return EnchantmentHelper.func_151386_g(angler) + PotionEffects26.luck(angler);
    }
}
