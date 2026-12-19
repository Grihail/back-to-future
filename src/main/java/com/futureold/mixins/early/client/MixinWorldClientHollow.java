package com.futureold.mixins.early.client;

import java.util.Set;

import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.IntHashMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.futureold.WorldHollow;

/** A replaced client world lets go of its entities ({@link WorldHollow}). */
@Mixin(WorldClient.class)
public abstract class MixinWorldClientHollow implements WorldHollow.Client {

    @Shadow
    private IntHashMap entityHashSet;

    @Shadow
    private Set entityList;

    @Shadow
    private Set entitySpawnQueue;

    @Shadow
    @Final
    private Set previousActiveChunkSet;

    @Override
    public void futureold$hollowClient() {
        if (this.entityHashSet != null) {
            this.entityHashSet.clearMap();
        }
        if (this.entityList != null) {
            this.entityList.clear();
        }
        if (this.entitySpawnQueue != null) {
            this.entitySpawnQueue.clear();
        }
        if (this.previousActiveChunkSet != null) {
            this.previousActiveChunkSet.clear();
        }
    }
}
