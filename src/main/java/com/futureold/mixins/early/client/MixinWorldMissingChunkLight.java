package com.futureold.mixins.early.client;

import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Client light stops at missing chunks instead of looping until its queue is full. */
@Mixin(World.class)
public abstract class MixinWorldMissingChunkLight {

    @Shadow
    public boolean isRemote;

    @Inject(method = "computeLightValue", at = @At("HEAD"), cancellable = true)
    private void futureold$missingChunk(int x, int y, int z, EnumSkyBlock type, CallbackInfoReturnable<Integer> cir) {
        if (this.isRemote && ((World) (Object) this).getChunkFromChunkCoords(x >> 4, z >> 4)
            .isEmpty()) {
            cir.setReturnValue(0);
        }
    }
}
