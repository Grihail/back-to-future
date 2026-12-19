package com.futureold.mixins.early;

import net.minecraft.world.ChunkCache;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The world of a ChunkCache: its getBiomeGenForCoords is client-only (@SideOnly), and a dedicated server's path
 * finder reads biomes through one ({@code Biomes3D.point}).
 */
@Mixin(ChunkCache.class)
public interface AccessorChunkCache {

    @Accessor("worldObj")
    World futureold$world();
}
