package com.futureold.mixins.late;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.tileentity.TileEntityChest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Chests;

/** CodeChickenLib joins a chest with its other half only, not with any chest beside it. */
@Pseudo
@Mixin(targets = "codechicken.lib.inventory.InventoryUtils", remap = false)
public abstract class MixinCodeChickenChests {

    @Inject(method = "getChest", at = @At("HEAD"), cancellable = true, require = 0)
    private static void futureold$otherHalf(TileEntityChest chest, CallbackInfoReturnable<IInventory> cir) {
        if (Chests.applies(chest.getBlockType())) {
            TileEntityChest other = Chests.partner(chest);
            cir.setReturnValue(other == null ? chest : new InventoryLargeChest("container.chestDouble", other, chest));
        }
    }
}
