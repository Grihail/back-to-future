package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemFishFood;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Pufferfish gives Poison II and Nausea I, as in 26.3. */
@Mixin(ItemFishFood.class)
public abstract class MixinItemFishFood {

    @Redirect(
        method = "onFoodEaten",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;addPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"))
    private void futureold$pufferfish(EntityPlayer p, PotionEffect e) {
        int id = e.getPotionID();
        int amplifier = id == Potion.poison.id ? 1 : id == Potion.confusion.id ? 0 : e.getAmplifier();
        p.addPotionEffect(new PotionEffect(id, e.getDuration(), amplifier));
    }
}
