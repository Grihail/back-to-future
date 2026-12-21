package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.IMerchant;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.SlotMerchantResult;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.advancement.Triggers;

/** Fires villager_trade for trades made in 1.7.10's merchant window. */
@Mixin(SlotMerchantResult.class)
public abstract class MixinSlotMerchantResultAdvancements {

    @Shadow
    @Final
    private IMerchant theMerchant;

    @Inject(
        method = "onPickupFromSlot",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/IMerchant;useRecipe(Lnet/minecraft/village/MerchantRecipe;)V", shift = At.Shift.AFTER))
    private void futureold$villagerTrade(EntityPlayer player, ItemStack result, CallbackInfo ci) {
        if (this.theMerchant instanceof Entity villager && !player.worldObj.isRemote) {
            Triggers.villagerTrade(player, villager, result);
        }
    }
}
