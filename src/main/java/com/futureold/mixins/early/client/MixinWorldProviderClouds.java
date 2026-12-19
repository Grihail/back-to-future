package com.futureold.mixins.early.client;

import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.compat.Height;

/**
 * The clouds of a world "Default (26.3)" kept above 26.3's y (compat/Height.shift) are drawn as high above its land as
 * 26.3's: the world type's cloud height is 26.3's y.
 */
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
