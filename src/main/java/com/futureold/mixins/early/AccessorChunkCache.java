package com.futureold.mixins.early;

import net.minecraft.world.ChunkCache;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accessor for ChunkCache's world, since its biome getter is client-only. */
@Mixin(ChunkCache.class)
public interface AccessorChunkCache {

    @Accessor("worldObj")
    World futureold$world();
}
