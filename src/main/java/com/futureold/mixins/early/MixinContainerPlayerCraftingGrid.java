package com.futureold.mixins.early;

import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.compat.Hodgepodge;

/**
 * The player's crafting grid and its output where 1.7.10 has them (compat/Hodgepodge): Hodgepodge's
 * moveInventoryCraftingGrid moves slots 0 to 4 at the end of the constructor; at priority 1100 this runs after it and
 * moves them back, if they were moved (the output at 1.7.10's 144, 36 shifted by Hodgepodge's).
 */
@Mixin(value = ContainerPlayer.class, priority = 1100)
public abstract class MixinContainerPlayerCraftingGrid extends Container {

    @Inject(method = "<init>", at = @At("RETURN"))
    private void futureold$craftingGridBack(CallbackInfo ci) {
        Slot output = (Slot) this.inventorySlots.get(0);
        if (output.xDisplayPosition != 144 + Hodgepodge.DX || output.yDisplayPosition != 36 + Hodgepodge.DY) {
            return;
        }
        Hodgepodge.movedCraftingGrid = true;
        for (int i = 0; i < 5; i++) {
            Slot slot = (Slot) this.inventorySlots.get(i);
            slot.xDisplayPosition -= Hodgepodge.DX;
            slot.yDisplayPosition -= Hodgepodge.DY;
        }
    }
}
