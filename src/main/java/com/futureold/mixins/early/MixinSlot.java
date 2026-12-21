package com.futureold.mixins.early;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.item.ModEnchantments;

/** Curse of Binding keeps armor in its slot outside creative. */
@Mixin(Slot.class)
public abstract class MixinSlot {

    @Shadow
    @Final
    private int slotIndex;

    @Inject(method = "canTakeStack", at = @At("HEAD"), cancellable = true)
    private void futureold$binding(EntityPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (!ModEnchantments.canTakeArmor((Slot) (Object) this, this.slotIndex, player)) {
            cir.setReturnValue(false);
        }
    }
}
