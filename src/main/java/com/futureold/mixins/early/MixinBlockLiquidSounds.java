package com.futureold.mixins.early;

import net.minecraft.block.BlockLiquid;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.FutureOld;

/** Lava meeting water plays 26.3's lava extinguish sound. */
@Mixin(BlockLiquid.class)
public abstract class MixinBlockLiquidSounds {

    @ModifyArg(
        method = "func_149799_m",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;playSoundEffect(DDDLjava/lang/String;FF)V"),
        index = 3)
    private String futureold$extinguish(String sound) {
        return FutureOld.MOD_ID + ":block.lava.extinguish";
    }
}
