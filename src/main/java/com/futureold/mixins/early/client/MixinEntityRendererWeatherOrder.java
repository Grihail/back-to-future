package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.client.ParticleOrder;

/**
 * The rain and snow: vanilla's call before the water skipped when they are drawn after it (client/ParticleOrder,
 * {@link MixinEntityRenderer}). Its own mixin at priority 1100: Dynamic Surroundings replaces renderRainSnow by an
 * overwrite at 1001, and a mixin injects into a method another mixin merged only from a higher priority.
 */
@Mixin(value = EntityRenderer.class, priority = 1100)
public abstract class MixinEntityRendererWeatherOrder {

    @Inject(method = "renderRainSnow", at = @At("HEAD"), cancellable = true)
    private void futureold$weatherAfterWater(float partial, CallbackInfo ci) {
        if (ParticleOrder.skipWeather()) {
            ci.cancel();
        }
    }
}
