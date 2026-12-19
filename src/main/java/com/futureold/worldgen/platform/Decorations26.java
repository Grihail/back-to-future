package com.futureold.worldgen.platform;

import java.util.LinkedHashMap;
import java.util.Map;

import com.futureold.worldgen.world.level.chunk.ChunkAccess;

/**
 * 26.3's FEATURES step over the columns of {@link Terrain26}: a chunk is done when the chunks next to it (3×3) have had
 * their features, as 26.3 holds a chunk until its neighbours' features have written into it. A column is decorated in
 * a region of its 3×3 terrain ({@link WorldGenRegion26}); decorations go one at a time (they write into neighbours),
 * terrains in any thread.
 * <p>
 * Columns are kept by last use. A column holds what its decorated neighbours wrote into it until its chunk goes into
 * the world ({@link #placed}), as 26.3 keeps a proto chunk: dropped before, it would be made again from the bare terrain
 * while its neighbours, decorated, would not write again: their trees cut at the chunk's border. So over
 * {@link #CAPACITY} the columns placed are dropped first (nothing writes into a placed chunk any more: its neighbours
 * are all decorated), and they stay known as decorated ({@link #placed}). Only over {@link #HARD_CAPACITY} (columns
 * asked for ahead and never placed) is the oldest of the others dropped, its neighbours' features in it then lost.
 */
public final class Decorations26 {

    private static final int CAPACITY = 2048;
    private static final int HARD_CAPACITY = 2 * CAPACITY;

    private final Terrain26 terrain;
    private final Object decorating = new Object();
    private final LinkedHashMap<Long, Column> columns = new LinkedHashMap<>(256, 0.75F, true);
    /** The columns whose chunk is in the world: decorated, and every neighbour of theirs too. */
    private final java.util.Set<Long> placed = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final class Column {

        /** The bare terrain: made by the first thread that comes to it, once; the others wait for it. */
        final java.util.concurrent.FutureTask<ChunkAccess> made;
        volatile boolean decorated;
        /** Its faces on blocks without support taken away ({@link #settle}). */
        volatile boolean settled;
        /** Its terrain threw: the next one to ask makes it again. */
        volatile boolean failed;

        Column(java.util.concurrent.Callable<ChunkAccess> terrain) {
            this.made = new java.util.concurrent.FutureTask<>(terrain);
        }

        ChunkAccess chunk() {
            made.run();
            try {
                return com.google.common.util.concurrent.Uninterruptibles.getUninterruptibly(made);
            } catch (java.util.concurrent.ExecutionException e) {
                failed = true;
                throw new IllegalStateException("26.4's terrain failed", e.getCause());
            }
        }
    }

    public Decorations26(Terrain26 terrain) {
        this.terrain = terrain;
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    /** The chunk after FEATURES: its own and its neighbours' features in it. */
    public ChunkAccess finished(int cx, int cz) {
        // the terrains its neighbours' features need: those no thread has begun are made here, then the others' are
        // waited for (threads making chunks next to each other share the work)
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (Math.abs(dx) < 2 && Math.abs(dz) < 2 || needed(cx, cz, dx, dz)) {
                    column(cx + dx, cz + dz).made.run();
                }
            }
        }
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                decorate(cx + dx, cz + dz);
            }
        }
        Column c = column(cx, cz);
        if (!c.settled) {
            settle(cx, cz, c);
        }
        return c.chunk();
    }

    /**
     * Not 26.3: the faces of glow lichen, sculk veins and the like (MultifaceBlock) and of vines that lost their support
     * go, as 26.3's updateShape takes them when a neighbour changes; one without a face left is air. 26.3 leaves them in
     * the air (MC-266736, MC-269405): a neighbour's feature writes them into a chunk before that chunk's structure or
     * feature takes their support away, and structures do not update their neighbours' shapes (a jigsaw piece's known
     * shape, a stronghold's placeBlock). Done once the chunk's neighbours are decorated (nothing writes into it any
     * more), from the top down (a vine's side is also held by the vine above).
     */
    private static boolean hasAnyFace(com.futureold.worldgen.world.level.block.state.BlockState state) {
        for (com.futureold.worldgen.core.Direction d : com.futureold.worldgen.core.Direction.values()) {
            if (com.futureold.worldgen.world.level.block.MultifaceBlock.hasFace(state, d)) {
                return true;
            }
        }
        return false;
    }

    /** {@link #settle}'s ticks: none (a waterlogged one's water tick, which updateShape asks for, is the game's). */
    private static final com.futureold.worldgen.world.level.ScheduledTickAccess NO_TICKS = new com.futureold.worldgen.world.level.ScheduledTickAccess() {

        @Override
        public void scheduleTick(com.futureold.worldgen.core.BlockPos pos, com.futureold.worldgen.world.level.block.Block type, int tickDelay) {}

        @Override
        public void scheduleTick(com.futureold.worldgen.core.BlockPos pos, com.futureold.worldgen.world.level.material.Fluid type, int tickDelay) {}

        @Override
        public com.futureold.worldgen.world.ticks.LevelTickAccess<com.futureold.worldgen.world.level.block.Block> getBlockTicks() {
            return (pos, type) -> false;
        }

        @Override
        public com.futureold.worldgen.world.ticks.LevelTickAccess<com.futureold.worldgen.world.level.material.Fluid> getFluidTicks() {
            return (pos, type) -> false;
        }
    };

    private void settle(int cx, int cz, Column c) {
        ChunkAccess[] around = new ChunkAccess[9];
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                around[dx + 1 + (dz + 1) * 3] = dx == 0 && dz == 0 ? c.chunk() : column(cx + dx, cz + dz).chunk();
            }
        }
        synchronized (decorating) {
            if (c.settled) {
                return;
            }
            WorldGenRegion26 region = new WorldGenRegion26(terrain, around);
            ChunkAccess chunk = c.chunk();
            com.futureold.worldgen.core.BlockPos.MutableBlockPos pos = new com.futureold.worldgen.core.BlockPos.MutableBlockPos();
            com.futureold.worldgen.core.BlockPos.MutableBlockPos neighbour = new com.futureold.worldgen.core.BlockPos.MutableBlockPos();
            for (int si = chunk.getSectionsCount() - 1; si >= 0; si--) {
                com.futureold.worldgen.world.level.block.state.BlockState[] section = chunk.section(si);
                if (section == null) {
                    continue;
                }
                int y0 = com.futureold.worldgen.core.SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(si));
                for (int i = section.length - 1; i >= 0; i--) {
                    com.futureold.worldgen.world.level.block.state.BlockState s = section[i];
                    if (s == null || !(s.getBlock() instanceof com.futureold.worldgen.world.level.block.MultifaceBlock
                        || s.getBlock() instanceof com.futureold.worldgen.world.level.block.VineBlock)) {
                        continue;
                    }
                    pos.set(cx << 4 | i & 15, y0 + (i >> 8), cz << 4 | i >> 4 & 15);
                    com.futureold.worldgen.world.level.block.state.BlockState updated = s;
                    for (com.futureold.worldgen.core.Direction d : com.futureold.worldgen.core.Direction.values()) {
                        if (updated.isAir()) {
                            break;
                        }
                        neighbour.setWithOffset(pos, d);
                        updated = updated.updateShape(region, NO_TICKS, pos, d, neighbour, region.getBlockState(neighbour), region.getRandom());
                    }
                    if (updated.getBlock() instanceof com.futureold.worldgen.world.level.block.MultifaceBlock && !hasAnyFace(updated)) {
                        updated = com.futureold.worldgen.world.level.block.Blocks.AIR.defaultBlockState();
                    }
                    if (updated != s) {
                        // the water of a waterlogged one stays (26.3's would flow back in)
                        if (updated.isAir() && !s.getFluidState().isEmpty()) {
                            updated = s.getFluidState().createLegacyBlock();
                        }
                        region.setBlock(pos, updated, 2, 512);
                    }
                }
            }
            c.settled = true;
        }
    }

    public Terrain26 terrain() {
        return terrain;
    }

    /** A finished chunk with the chunks next to it, as a level to read (26.3's level around a full chunk). */
    WorldGenRegion26 levelAround(int cx, int cz) {
        finished(cx, cz);
        ChunkAccess[] around = new ChunkAccess[9];
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                around[dx + 1 + (dz + 1) * 3] = column(cx + dx, cz + dz).chunk();
            }
        }
        return new WorldGenRegion26(terrain, around);
    }

    /** A chunk two away is needed only by a neighbour between them not decorated yet. */
    private boolean needed(int cx, int cz, int dx, int dz) {
        for (int nz = Math.max(-1, dz - 1); nz <= Math.min(1, dz + 1); nz++) {
            for (int nx = Math.max(-1, dx - 1); nx <= Math.min(1, dx + 1); nx++) {
                long k = key(cx + nx, cz + nz);
                if (placed.contains(k)) {
                    continue;
                }
                Column c;
                synchronized (columns) {
                    c = columns.get(k);
                }
                if (c == null || !c.decorated) {
                    return true;
                }
            }
        }
        return false;
    }

    private Column column(int cx, int cz) {
        long k = key(cx, cz);
        synchronized (columns) {
            Column c = columns.get(k);
            if (c == null || c.failed) {
                c = new Column(() -> terrain.buildTerrain(cx, cz));
                columns.put(k, c);
                if (columns.size() > CAPACITY) {
                    trim();
                }
            }
            return c;
        }
    }

    /** Under the lock of columns: the placed ones, oldest first, down to 3/4 of CAPACITY; then the oldest over the hard cap. */
    private void trim() {
        java.util.Iterator<Map.Entry<Long, Column>> it = columns.entrySet().iterator();
        while (it.hasNext() && columns.size() > CAPACITY * 3 / 4) {
            if (placed.contains(it.next().getKey())) {
                it.remove();
            }
        }
        it = columns.entrySet().iterator();
        while (it.hasNext() && columns.size() > HARD_CAPACITY) {
            it.next();
            it.remove();
        }
    }

    /**
     * The chunk of the column is in the world (server thread, when it is assembled): nothing will write into it again,
     * its column can be dropped and is not decorated again.
     */
    public void placed(int cx, int cz) {
        placed.add(key(cx, cz));
    }

    /** The world is unloaded: its columns go (another mod holding the world must not hold gigabytes of them). */
    void clear() {
        synchronized (columns) {
            columns.clear();
        }
        placed.clear();
    }

    private void decorate(int cx, int cz) {
        if (placed.contains(key(cx, cz))) {
            return;
        }
        Column c = column(cx, cz);
        if (c.decorated) {
            return;
        }
        ChunkAccess[] around = new ChunkAccess[9];
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                around[dx + 1 + (dz + 1) * 3] = dx == 0 && dz == 0 ? c.chunk() : column(cx + dx, cz + dz).chunk();
            }
        }
        synchronized (decorating) {
            if (c.decorated) {
                return;
            }
            terrain.applyBiomeDecoration(new WorldGenRegion26(terrain, around), c.chunk());
            c.decorated = true;
        }
    }
}
