package com.futureold.mixins.early;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.futureold.worldgen.platform.WorldTypes26;

/** A dedicated server's new "default" world uses the 26.4 world type. */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServerWorldType {

    /** Around the spawn's chunk: a player appears within 10 blocks, and a chunk's light needs two more. */
    @Unique
    private static final int futureold$SPAWN_CHUNKS = 3;

    @Shadow
    public WorldServer[] worldServers;

    @Shadow
    public abstract boolean isServerRunning();

    @Shadow
    protected abstract void outputPercentRemaining(String message, int percent);

    @Shadow
    protected abstract void clearCurrentTask();

    @Shadow
    protected abstract void setUserMessage(String message);

    @ModifyVariable(method = "loadAllWorlds", at = @At("HEAD"), argsOnly = true)
    private WorldType futureold$newDefault(WorldType type) {
        return WorldTypes26.forNew(type);
    }

    /** Only generate chunks where the player spawns before the world opens, not 1.7.10's 25x25. */
    @Inject(method = "initialWorldChunkLoad", at = @At("HEAD"), cancellable = true)
    private void futureold$spawnChunks(CallbackInfo ci) {
        WorldServer world = this.worldServers[0];
        if (!WorldTypes26.is26(world)) {
            return;
        }
        ci.cancel();
        this.setUserMessage("menu.generatingTerrain");
        ChunkCoordinates spawn = world.getSpawnPoint();
        for (int r = 0; r <= futureold$SPAWN_CHUNKS; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r && this.isServerRunning()) {
                        world.theChunkProviderServer.loadChunk((spawn.posX >> 4) + dx, (spawn.posZ >> 4) + dz);
                    }
                }
            }
            this.outputPercentRemaining("Preparing spawn area", (r + 1) * 100 / (futureold$SPAWN_CHUNKS + 1));
        }
        this.clearCurrentTask();
    }
}
