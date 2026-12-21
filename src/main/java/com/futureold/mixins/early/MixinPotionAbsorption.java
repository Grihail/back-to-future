package com.futureold.mixins.early;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.PotionAbsoption;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.VanillaEffects;

/** Absorption as 26.3: at least 4 a level when added, capped at 0 when removed. */
@Mixin(PotionAbsoption.class)
public abstract class MixinPotionAbsorption {

    @Redirect(
        method = "applyAttributesModifiersToEntity",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;setAbsorptionAmount(F)V"))
    private void futureold$added(EntityLivingBase e, float added) {
        VanillaEffects.absorptionAdded(e, added - e.getAbsorptionAmount());
    }

    @Redirect(
        method = "removeAttributesModifiersFromEntity",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;setAbsorptionAmount(F)V"))
    private void futureold$removed(EntityLivingBase e, float left) {
        VanillaEffects.absorptionRemoved(e);
    }
}
