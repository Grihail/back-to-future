package com.futureold.mixins.early;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionHelper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.futureold.entity.PotionEffects26;

/** Potion swirl color ignores freezing; priority 1100 to apply after Hodgepodge's overwrite. */
@Mixin(value = EntityLivingBase.class, priority = 1100)
public abstract class MixinEntityLivingBasePotionColor {

    @Redirect(
        method = "updatePotionEffects",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/potion/PotionHelper;calcPotionLiquidColor(Ljava/util/Collection;)I"))
    private int futureold$swirlColor(Collection<PotionEffect> effects) {
        if (PotionEffects26.FREEZING == null || effects == null) {
            return PotionHelper.calcPotionLiquidColor(effects);
        }
        List<PotionEffect> others = new ArrayList<>();
        for (PotionEffect e : effects) {
            if (e.getPotionID() != PotionEffects26.FREEZING.id) {
                others.add(e);
            }
        }
        if (others.size() == effects.size()) {
            return PotionHelper.calcPotionLiquidColor(effects);
        }
        return others.isEmpty() ? 0 : PotionHelper.calcPotionLiquidColor(others);
    }
}
