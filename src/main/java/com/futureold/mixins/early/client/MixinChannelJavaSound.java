package com.futureold.mixins.early.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import paulscode.sound.libraries.ChannelJavaSound;

/** Flushes the Java Sound line on stop so a stopped stream doesn't play out its buffer. */
@Mixin(value = ChannelJavaSound.class, remap = false)
public abstract class MixinChannelJavaSound {

    @Inject(method = "stop", at = @At("RETURN"), remap = false)
    private void futureold$dropBuffered(CallbackInfo ci) {
        ChannelJavaSound self = (ChannelJavaSound) (Object) this;
        if (self.channelType == 1 && self.sourceDataLine != null) {
            self.sourceDataLine.flush();
        }
    }
}
