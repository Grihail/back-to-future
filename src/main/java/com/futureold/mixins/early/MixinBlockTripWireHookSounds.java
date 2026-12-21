package com.futureold.mixins.early;

import net.minecraft.block.BlockTripWireHook;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.FutureOld;

/** Tripwire hook sounds: 26.3's click on, click off, attach and detach. */
@Mixin(BlockTripWireHook.class)
public abstract class MixinBlockTripWireHookSounds {

    @ModifyArg(
        method = "func_150135_a",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;playSoundEffect(DDDLjava/lang/String;FF)V", ordinal = 0),
        index = 3)
    private String futureold$clickOn(String sound) {
        return FutureOld.MOD_ID + ":block.tripwire.click_on";
    }

    @ModifyArg(
        method = "func_150135_a",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;playSoundEffect(DDDLjava/lang/String;FF)V", ordinal = 1),
        index = 3)
    private String futureold$clickOff(String sound) {
        return FutureOld.MOD_ID + ":block.tripwire.click_off";
    }

    @ModifyArg(
        method = "func_150135_a",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;playSoundEffect(DDDLjava/lang/String;FF)V", ordinal = 2),
        index = 3)
    private String futureold$attach(String sound) {
        return FutureOld.MOD_ID + ":block.tripwire.attach";
    }

    @ModifyArg(
        method = "func_150135_a",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;playSoundEffect(DDDLjava/lang/String;FF)V", ordinal = 3),
        index = 3)
    private String futureold$detach(String sound) {
        return FutureOld.MOD_ID + ":block.tripwire.detach";
    }
}
