package com.futureold.mixins.early;

import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accessor for World's spawnHostileMobs and unloaded entities. */
@Mixin(World.class)
public interface AccessorWorld {

    @Accessor("spawnHostileMobs")
    boolean futureold$spawnHostileMobs();

    /** World.unloadedEntityList: those of chunks unloaded, removed at the next entity update. */
    @Accessor("unloadedEntityList")
    java.util.List<net.minecraft.entity.Entity> futureold$unloadedEntityList();

    /** World.activeChunkSet: the ticking chunks (MixinWorld: 26.3's), where natural spawning spawns (entity/spawn). */
    @Accessor("activeChunkSet")
    java.util.Set<net.minecraft.world.ChunkCoordIntPair> futureold$activeChunkSet();
}
