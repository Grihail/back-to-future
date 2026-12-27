package com.futureold.mixins.early;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.worldgen.platform.ChunkProvider26;

/** The first light of the chunks 26.4's generator makes (worldgen/platform/FirstLight), before ExtendedHeight's, which lights a chunk after its neighbour is sent. */
@Mixin(value = Chunk.class, priority = 900)
public abstract class MixinChunkFirstLight26 {

    @Shadow
    public World worldObj;

    @Inject(method = "func_150809_p", at = @At("HEAD"), cancellable = true)
    private void futureold$firstLight(CallbackInfo ci) {
        if (!this.worldObj.isRemote && ChunkProvider26.firstLight(this.worldObj, (Chunk) (Object) this)) {
            ci.cancel();
        }
    }
}
