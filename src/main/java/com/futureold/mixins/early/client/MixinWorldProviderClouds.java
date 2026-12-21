package com.futureold.mixins.early.client;

import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.compat.Height;

/** Clouds in a "Default (26.3)" world sit as high above the land as in 26.3. */
@Mixin(WorldProvider.class)
public abstract class MixinWorldProviderClouds {

    @Shadow
    public World worldObj;

    @Inject(method = "getCloudHeight", at = @At("RETURN"), cancellable = true)
    private void futureold$shiftedClouds(CallbackInfoReturnable<Float> cir) {
        int shift = Height.shift(this.worldObj);
        if (shift != 0) {
            cir.setReturnValue(cir.getReturnValueF() + shift);
        }
    }
}
