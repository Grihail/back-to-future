package com.futureold.mixins.early;

import net.minecraft.enchantment.EnchantmentDamage;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.ItemMace;

/** Smite and Bane of Arthropods go on the mace at the anvil, Sharpness does not. */
@Mixin(EnchantmentDamage.class)
public abstract class MixinEnchantmentDamage {

    /** 0 all (Sharpness), 1 undead (Smite), 2 arthropods (Bane of Arthropods). */
    @Shadow
    @Final
    public int damageType;

    @Inject(method = "canApply", at = @At("HEAD"), cancellable = true)
    private void futureold$onMace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.getItem() instanceof ItemMace && this.damageType != 0) {
            cir.setReturnValue(true);
        }
    }
}
