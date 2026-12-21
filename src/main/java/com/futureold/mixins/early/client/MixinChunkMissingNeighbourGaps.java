package com.futureold.mixins.early.client;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/** The client rechecks sky light gaps only once it has the chunks around, like the server. */
@Mixin(Chunk.class)
public abstract class MixinChunkMissingNeighbourGaps {

    @Shadow
    public World worldObj;

    @Shadow
    @Final
    public int xPosition;

    @Shadow
    @Final
    public int zPosition;

    @ModifyExpressionValue(
        method = "recheckGaps",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;doChunksNearChunkExist(IIII)Z"))
    private boolean futureold$neighboursThere(boolean exist) {
        if (!exist || !this.worldObj.isRemote) {
            return exist;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (this.worldObj.getChunkFromChunkCoords(this.xPosition + dx, this.zPosition + dz)
                    .isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }
}
