package com.futureold.mixins.early;

import net.minecraft.world.WorldServer;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.futureold.entity.spawn.NaturalSpawner26;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/**
 * 1.7.10's natural spawning is not run where the mod's 26.3 pass is the world's ({@link NaturalSpawner26#runsIn}): it
 * spawned nothing there (no candidates), but it still walked its random positions first, and those up to 15 blocks
 * past the spawn chunks loaded or generated chunks on the server thread (canCreatureTypeSpawnAtLocation's
 * doesBlockHaveSolidTopSurface) — a new 26.3 column there took 150–700 ms. Not by a mixin on SpawnerAnimals (Hodgepodge
 * and ArchaicFix rewrite it) nor on its call in WorldServer.tick (ExtendedHeight redirects it): the call gets neither
 * hostile nor peaceful, and SpawnerAnimals.findChunksForSpawning returns at once without either. The mod's pass reads
 * World.spawnHostileMobs itself.
 */
@Mixin(WorldServer.class)
public abstract class MixinWorldServerVanillaSpawns {

    @ModifyExpressionValue(
        method = "tick",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/world/WorldServer;spawnHostileMobs:Z",
            opcode = Opcodes.GETFIELD))
    private boolean futureold$noVanillaHostile(boolean spawn) {
        return spawn && !NaturalSpawner26.runsIn((WorldServer) (Object) this);
    }

    @ModifyExpressionValue(
        method = "tick",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/world/WorldServer;spawnPeacefulMobs:Z",
            opcode = Opcodes.GETFIELD))
    private boolean futureold$noVanillaPeaceful(boolean spawn) {
        return spawn && !NaturalSpawner26.runsIn((WorldServer) (Object) this);
    }
}
