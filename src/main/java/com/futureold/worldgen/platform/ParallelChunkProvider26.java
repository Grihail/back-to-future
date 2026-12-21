package com.futureold.worldgen.platform;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import io.github.extendedheight.api.gen.ColumnContext;
import io.github.extendedheight.api.gen.IParallelTerrain;
import io.github.extendedheight.api.gen.ParallelTerrain;
import io.github.extendedheight.api.gen.SectionContext;

import com.futureold.worldgen.world.level.chunk.ChunkAccess;

/** ChunkProvider26 through ExtendedHeight's parallel terrain API. */
final class ParallelChunkProvider26 extends ChunkProvider26 implements IParallelTerrain {

    ParallelChunkProvider26(World world, Terrain26.Dimension dimension) {
        super(world, dimension, false);
    }

    @Override
    boolean lightsItself() {
        return false;
    }

    @Override
    public void generateColumn(ColumnContext ctx) {
        int cx = ctx.cx(), cz = ctx.cz();
        aheadOf(cx, cz);
        ChunkAccess chunk = column(cx, cz);
        int top = chunk.getHighestFilledSectionIndex();
        if (top < 0) {
            ctx.setSectionRange(1, 0);
        } else {
            // the world's sections: 26.3's moved up by the shift (ChunkProvider26.shift)
            ctx.setSectionRange(chunk.getSectionYFromSectionIndex(0) + (shift >> 4), chunk.getSectionYFromSectionIndex(top) + (shift >> 4));
        }
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                ctx.setBiome(x, z, vanillaColumn((cx << 4) + x, (cz << 4) + z));
            }
        }
    }

    @Override
    public void generateSection(SectionContext ctx) {
        section(ctx.cx(), ctx.cz(), ctx.sy() - (shift >> 4), ctx.writer()::set);
    }

    /** Lights whole columns so side-open caves below y 63 get sky light. */
    @Override
    public boolean lightsWholeColumn() {
        return true;
    }

    @Override
    public void onChunkAssembled(World world, Chunk chunk) {
        if (terrain.dimension() != Terrain26.Dimension.OVERWORLD) {
// ExtendedHeight lights 0-255 like 1.7.10, so the Nether needs relight checks
            chunk.resetRelightChecks();
        }
        assembled(chunk);
    }

    /** How far around a chunk asked for now the worker threads are given the chunks not loaded yet. */
    private static final int AHEAD = 6;

    /** Hands unloaded neighbors to worker threads before making this column on the server thread. */
    private void aheadOf(int cx, int cz) {
        if (!onServerThread()) {
            return;
        }
        net.minecraft.world.chunk.IChunkProvider loaded = world.getChunkProvider();
        for (int dx = -AHEAD; dx <= AHEAD; dx++) {
            for (int dz = -AHEAD; dz <= AHEAD; dz++) {
                if ((dx != 0 || dz != 0) && !loaded.chunkExists(cx + dx, cz + dz)) {
                    ParallelTerrain.prefetch(world, this, cx + dx, cz + dz);
                }
            }
        }
    }

    @Override
    public Chunk provideChunk(int cx, int cz) {
        return ParallelTerrain.provideChunk(world, this, cx, cz);
    }
}
