package com.futureold.mixins.early;

import net.minecraft.tileentity.TileEntityDispenser;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.block.LootContainers;

/** A dispenser unpacks its loot before picking a random slot. */
@Mixin(TileEntityDispenser.class)
public abstract class MixinTileEntityDispenserLoot {

    @Inject(method = "func_146017_i", at = @At("HEAD"))
    private void futureold$unpackBeforeDispensing(CallbackInfoReturnable<Integer> cir) {
        LootContainers.unpack(this, null);
    }
}
