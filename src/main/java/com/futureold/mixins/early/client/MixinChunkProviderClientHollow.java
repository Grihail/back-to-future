package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.util.LongHashMap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.futureold.WorldHollow;

/** The chunk provider of a replaced client world lets go of its chunks ({@link WorldHollow}). */
@Mixin(ChunkProviderClient.class)
public abstract class MixinChunkProviderClientHollow implements WorldHollow.Part {

    @Shadow
    private LongHashMap chunkMapping;

    @Shadow
    private List chunkListing;

    @Override
    public int futureold$hollow() {
        int n = this.chunkListing == null ? 0 : this.chunkListing.size();
        this.chunkMapping = new LongHashMap();
        if (this.chunkListing != null) {
            this.chunkListing.clear();
        }
        return n;
    }
}
