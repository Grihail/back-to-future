package com.futureold.mixins.early.client;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.multiplayer.WorldClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A minecart doesn't start its sound when added to the client; it starts when it moves. */
@Mixin(WorldClient.class)
public abstract class MixinWorldClientMinecartSound {

    @Redirect(
        method = "spawnEntityInWorld",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/audio/SoundHandler;playSound(Lnet/minecraft/client/audio/ISound;)V"))
    private void futureold$noIdleMinecartSound(SoundHandler handler, ISound sound) {}
}
