package com.futureold.mixins.early.client;

import net.minecraft.client.audio.SoundManager;
import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In free flight the sound listener rolls with the camera. */
@Mixin(SoundManager.class)
public abstract class MixinSoundManager {

    @Inject(method = "setListener", at = @At("TAIL"))
    private void futureold$flightListener(EntityPlayer player, float partial, CallbackInfo ci) {
        com.futureold.client.FlightWind.orientListener((SoundManager) (Object) this, partial);
    }
}
