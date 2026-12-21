package com.futureold.mixins.early;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentDamage;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.ItemMace;
import com.futureold.item.VanillaEnchantments;

/** Fire Aspect goes on the mace; Smite and Bane of Arthropods only at the anvil. */
@Mixin(Enchantment.class)
public abstract class MixinEnchantment {

    @Inject(method = "canApply", at = @At("HEAD"), cancellable = true)
    private void futureold$fireAspectOnMace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this == Enchantment.fireAspect && stack.getItem() instanceof ItemMace) {
            cir.setReturnValue(true);
            return;
        }
        Boolean applies = VanillaEnchantments.canApply((Enchantment) (Object) this, stack);
        if (applies != null) {
            cir.setReturnValue(applies);
        }
    }

    @Inject(method = "canApplyAtEnchantingTable", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$notAtTableOnMace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (stack.getItem() instanceof ItemMace && (self == Enchantment.fireAspect || self instanceof EnchantmentDamage)) {
            cir.setReturnValue(false);
            return;
        }
        Boolean applies = VanillaEnchantments.atTable((Enchantment) self, stack);
        if (applies != null) {
            cir.setReturnValue(applies);
        }
    }

    /** Exclusive enchantment sets apply both ways. */
    @Inject(method = "canApplyTogether", at = @At("HEAD"), cancellable = true)
    private void futureold$exclusiveSets(Enchantment other, CallbackInfoReturnable<Boolean> cir) {
        if (com.futureold.item.ModEnchantments.excludes((Enchantment) (Object) this, other)) {
            cir.setReturnValue(false);
        }
    }
}
