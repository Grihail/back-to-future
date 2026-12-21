package com.futureold.mixins.early;

import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.futureold.worldgen.platform.ChunkProvider26;

/** Doesn't wait for new chunks of a 26.4 world without ExtendedHeight; worker threads deliver them. */
@Mixin(ChunkProviderServer.class)
public abstract class MixinChunkProviderServerAsync26 {

    @Shadow
    public WorldServer worldObj;

    @Inject(
        method = "loadChunk(IILjava/lang/Runnable;)Lnet/minecraft/world/chunk/Chunk;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false)
    private void futureold$defer(int x, int z, Runnable callback, CallbackInfoReturnable<Chunk> cir) {
        if (callback != null && ChunkProvider26.defer(this.worldObj, x, z, callback)) {
            cir.setReturnValue(null);
        }
    }
}
