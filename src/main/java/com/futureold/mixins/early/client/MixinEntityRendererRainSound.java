package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.FutureOld;

/** Rain above a roofed player plays 26.3's weather.rain.above. */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRendererRainSound {

    @ModifyArg(
        method = "addRainParticles",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/WorldClient;playSound(DDDLjava/lang/String;FFZ)V",
            ordinal = 0),
        index = 3)
    private String futureold$above(String sound) {
        return FutureOld.MOD_ID + ":weather.rain.above";
    }
}
