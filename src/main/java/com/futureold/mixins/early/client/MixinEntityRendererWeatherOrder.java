package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.ParticleOrder;

/** Skips vanilla's rain and snow before the water; priority 1100 to apply after Dynamic Surroundings. */
@Mixin(value = EntityRenderer.class, priority = 1100)
public abstract class MixinEntityRendererWeatherOrder {

    @Inject(method = "renderRainSnow", at = @At("HEAD"), cancellable = true)
    private void futureold$weatherAfterWater(float partial, CallbackInfo ci) {
        if (ParticleOrder.skipWeather()) {
            ci.cancel();
        }
    }
}
