package com.futureold.mixins.late;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NEI's plain spawner item (damage 0) is an empty spawner, not a pig one. */
@Mixin(targets = "codechicken.nei.ItemMobSpawner")
public abstract class MixinNEIItemMobSpawner {

    @Inject(method = "getMobTypeFromItemStack", at = @At("HEAD"), cancellable = true, remap = false)
    private void futureold$empty(ItemStack stack, CallbackInfoReturnable<String> cir) {
        if (stack.getItemDamage() == 0) {
            cir.setReturnValue(null);
        }
    }
}
