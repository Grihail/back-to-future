package com.futureold.mixins.late;

import net.minecraft.tileentity.TileEntityChest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.Chests;

/** AE2's buses join a chest with its other half only, not with any chest beside it. */
@Pseudo
@Mixin(targets = "appeng.util.target.TileTarget", remap = false)
public abstract class MixinAppliedEnergisticsChests {

    @Inject(method = "findOtherChest", at = @At("HEAD"), cancellable = true, require = 0)
    private static void futureold$otherHalf(TileEntityChest chest, CallbackInfoReturnable<TileEntityChest> cir) {
        if (chest.getWorldObj() != null && Chests.applies(chest.getBlockType())) {
            cir.setReturnValue(Chests.partner(chest));
        }
    }
}
