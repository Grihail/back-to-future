package com.futureold.mixins.early;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.entity.EquipSounds;

/** 26.3 equip sounds when the server sees a slot change, not on the entity's first update. */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBaseEquipSounds {

    @Unique
    private boolean futureold$equipSeen;

    @Redirect(
        method = "onUpdate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/item/ItemStack;areItemStacksEqual(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;)Z"))
    private boolean futureold$changed(ItemStack now, ItemStack before) {
        boolean equal = ItemStack.areItemStacksEqual(now, before);
        if (!equal && now != null && this.futureold$equipSeen) {
            EntityLivingBase self = (EntityLivingBase) (Object) this;
            for (int slot = 0; slot < 5; slot++) {
                if (self.getEquipmentInSlot(slot) == now) {
                    EquipSounds.changed(self, slot, before, now);
                    break;
                }
            }
        }
        return equal;
    }

    @Inject(method = "onUpdate", at = @At("RETURN"))
    private void futureold$seen(CallbackInfo ci) {
        if (!((EntityLivingBase) (Object) this).worldObj.isRemote) {
            this.futureold$equipSeen = true;
        }
    }
}
