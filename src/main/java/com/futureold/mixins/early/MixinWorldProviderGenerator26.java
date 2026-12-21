package com.futureold.mixins.early;

import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.WorldProviderHell;
import net.minecraft.world.chunk.IChunkProvider;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.worldgen.platform.ChunkProvider26;

/** The Nether and End of a 26.3 world use 26.3 generation. */
@Mixin({ WorldProviderHell.class, WorldProviderEnd.class })
public abstract class MixinWorldProviderGenerator26 {

    @Inject(method = "createChunkGenerator", at = @At("HEAD"), cancellable = true)
    private void futureold$generator26(CallbackInfoReturnable<IChunkProvider> cir) {
        IChunkProvider generator = ChunkProvider26.forDimension(((WorldProvider) (Object) this).worldObj);
        if (generator != null) {
            cir.setReturnValue(generator);
        }
    }
}
