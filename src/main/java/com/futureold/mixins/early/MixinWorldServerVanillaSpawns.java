package com.futureold.mixins.early;

import net.minecraft.world.WorldServer;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.futureold.entity.spawn.NaturalSpawner26;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/** Skips 1.7.10's natural spawning where the mod's spawner runs, so it doesn't load chunks. */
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
