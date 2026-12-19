package com.futureold.mixins.early;

import java.util.List;
import java.util.Set;

import net.minecraft.util.LongHashMap;
import net.minecraft.world.gen.ChunkProviderServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.futureold.WorldHollow;

/**
 * The chunk provider of an unloaded server world lets go of its chunks ({@link WorldHollow}): they are saved by then.
 * LongHashMap has no clear, so the map is replaced (Hodgepodge's fast unload keeps this field).
 */
@Mixin(ChunkProviderServer.class)
public abstract class MixinChunkProviderServerHollow implements WorldHollow.Part {

    @Shadow
    public LongHashMap loadedChunkHashMap;

    @Shadow
    public List loadedChunks;

    @Shadow
    private Set chunksToUnload;

    @Override
    public int futureold$hollow() {
        int n = this.loadedChunks == null ? 0 : this.loadedChunks.size();
        this.loadedChunkHashMap = new LongHashMap();
        if (this.loadedChunks != null) {
            this.loadedChunks.clear();
        }
        if (this.chunksToUnload != null) {
            this.chunksToUnload.clear();
        }
        return n;
    }
}
