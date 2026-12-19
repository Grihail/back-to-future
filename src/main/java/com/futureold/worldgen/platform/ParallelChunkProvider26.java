package com.futureold.worldgen.platform;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import io.github.extendedheight.api.gen.ColumnContext;
import io.github.extendedheight.api.gen.IParallelTerrain;
import io.github.extendedheight.api.gen.ParallelTerrain;
import io.github.extendedheight.api.gen.SectionContext;

import com.futureold.worldgen.world.level.chunk.ChunkAccess;

/**
 * {@link ChunkProvider26} through ExtendedHeight (its fast API, {@link IParallelTerrain}): a world "Default (26.3)" of
 * 26.4's height ({@link WorldType26}), its Nether and End, made in the library's worker threads and lit by it. Loaded
 * only with ExtendedHeight.
 */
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

    /**
     * 26.3's light engine lights every block: a cave open to the side below y 63 gets sky light. 1.7.10's first light
     * of a column stops below 63 at the first opaque block, which left such caves and ravine walls dark (and the client
     * then relit them with a whole BFS per check: freezes).
     */
    @Override
    public boolean lightsWholeColumn() {
        return true;
    }

    @Override
    public void onChunkAssembled(World world, Chunk chunk) {
        if (terrain.dimension() != Terrain26.Dimension.OVERWORLD) {
            // 0…255 there: ExtendedHeight's light is 1.7.10's, whose Nether lights its lava and glowstone by the
            // chunk's relight checks (ChunkProviderHell)
            chunk.resetRelightChecks();
        }
        assembled(chunk);
    }

    /** How far around a chunk asked for now the worker threads are given the chunks not loaded yet. */
    private static final int AHEAD = 6;

    /**
     * ExtendedHeight's server asks for a chunk past this provider (ParallelTerrain.provideChunk in its own mixin): a
     * chunk not ready in its pool is computed on the server thread, one by one (a player joining asks for all in view
     * at once). So when this column is made on the server thread, the chunks around it not loaded yet are handed to the
     * worker threads first: while the server thread makes this one, they make the next.
     */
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
