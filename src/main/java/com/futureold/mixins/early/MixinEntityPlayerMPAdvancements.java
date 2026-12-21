package com.futureold.mixins.early;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.advancement.Triggers;

/** Server player advancements: inventory_changed and started_riding. */
@Mixin(EntityPlayerMP.class)
public abstract class MixinEntityPlayerMPAdvancements {

    @Inject(method = "sendSlotContents", at = @At("HEAD"))
    private void futureold$inventoryChanged(Container container, int index, ItemStack stack, CallbackInfo ci) {
        EntityPlayerMP self = (EntityPlayerMP) (Object) this;
        if (index >= 0 && index < container.inventorySlots.size()) {
            Slot slot = (Slot) container.inventorySlots.get(index);
            if (slot.inventory == self.inventory) {
                Triggers.inventoryChanged(self, stack);
            }
        }
    }

    @Inject(method = "mountEntity", at = @At("TAIL"))
    private void futureold$startedRiding(Entity vehicle, CallbackInfo ci) {
        EntityPlayerMP self = (EntityPlayerMP) (Object) this;
        if (vehicle != null && self.ridingEntity == vehicle) {
            Triggers.startedRiding(self);
        }
    }
}
