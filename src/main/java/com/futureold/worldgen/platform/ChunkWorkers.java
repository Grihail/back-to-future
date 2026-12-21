package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.chunk.storage.IChunkLoader;
import net.minecraftforge.common.DimensionManager;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Generates columns on worker threads ahead of time; new chunks for players are served as they finish. */
public final class ChunkWorkers {

    /** How far around a chunk asked for the chunks are made ahead. */
    private static final int AHEAD = 4;
    /** Columns made (or waiting) and not asked for yet: over it those farthest from the players are dropped. */
    private static final int CAPACITY = 768;

    private static final AtomicInteger THREADS = new AtomicInteger();
    private static final AtomicLong ORDER = new AtomicLong();
    /** Half the CPU cores, at most six, shared by all dimensions; idle threads end. */
    private static final ThreadPoolExecutor POOL = pool(Math.max(1, Math.min(6, Runtime.getRuntime().availableProcessors() / 2)));

    private static ThreadPoolExecutor pool(int threads) {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, new PriorityBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "futureold worldgen #" + THREADS.incrementAndGet());
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    private static final class Column extends FutureTask<ExtendedBlockStorage[]> implements Comparable<Column> {

        /** Changed only while it is not in the queue ({@link #reorder}). */
        private volatile int distance;
        private final long order = ORDER.getAndIncrement();

        Column(java.util.concurrent.Callable<ExtendedBlockStorage[]> made, int distance) {
            super(made);
            this.distance = distance;
        }

        @Override
        public int compareTo(Column o) {
            return distance != o.distance ? Integer.compare(distance, o.distance) : Long.compare(order, o.order);
        }
    }

    private final World world;
    private final ChunkProvider26 provider;
    private final boolean sky;
    private final Map<Long, Column> columns = new HashMap<>();
    private boolean closed;

    ChunkWorkers(World world, ChunkProvider26 provider) {
        this.world = world;
        this.provider = provider;
        this.sky = !world.provider.hasNoSky;
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    /** The sections of a column, made ahead or now (the server thread). */
    ExtendedBlockStorage[] take(int cx, int cz) {
        if (!ChunkProvider26.onServerThread()) {
            return provider.make(cx, cz, sky);
        }
        Column column = columns.remove(key(cx, cz));
        ahead(cx, cz);
        if (column != null) {
            // nothing when a thread has begun it: then it is waited for
            column.run();
            try {
                return column.get();
            } catch (InterruptedException e) {
                Thread.currentThread()
                    .interrupt();
            } catch (ExecutionException e) {
                org.apache.logging.log4j.LogManager.getLogger("futureold-worldgen")
                    .error("Chunk {}, {} failed in a worker thread; made again", cx, cz, e.getCause());
            }
        }
        return provider.make(cx, cz, sky);
    }

    private void ahead(int cx, int cz) {
        if (closed) {
            return;
        }
        for (int dz = -AHEAD; dz <= AHEAD; dz++) {
            for (int dx = -AHEAD; dx <= AHEAD; dx++) {
                if ((dx != 0 || dz != 0) && !begin(cx + dx, cz + dz)) {
                    return;
                }
            }
        }
    }

    /** Gives a column to the threads, if it is neither there nor with them; false: no room for it. */
    private boolean begin(int cx, int cz) {
        long k = key(cx, cz);
        if (columns.containsKey(k) || world.getChunkProvider()
            .chunkExists(cx, cz) || saved(cx, cz)) {
            return true;
        }
        int distance = distance(cx, cz);
        if (columns.size() >= CAPACITY && !makeRoom(distance)) {
            return false;
        }
        Column column = new Column(() -> provider.make(cx, cz, sky), distance);
        columns.put(k, column);
        POOL.execute(column);
        return true;
    }

    /** Drops a quarter of the columns no one asked for, the farthest from the players, if farther than this. */
    private boolean makeRoom(int distance) {
        List<long[]> farther = new ArrayList<>();
        for (Long k : columns.keySet()) {
            int d = distance((int) (k >> 32), (int) (long) k);
            if (d > distance) {
                farther.add(new long[] { d, k });
            }
        }
        farther.sort((a, b) -> Long.compare(b[0], a[0]));
        int drop = Math.min(farther.size(), CAPACITY / 4);
        for (int i = 0; i < drop; i++) {
            long k = farther.get(i)[1];
            Column column = columns.get(k);
            // one being made stays until it is done: what it leaves is dropped with it
            if (column.isDone() || POOL.remove(column)) {
                columns.remove(k);
                provider.forget((int) (k >> 32), (int) k);
            }
        }
        return columns.size() < CAPACITY;
    }

    // ---- the chunks players wait for ----

    /** The neighbourhood of a chunk waited for that is made with it: its insertion and other mods' populate reach there. */
    private static final int AROUND = 2;
    private final Map<Long, List<Runnable>> waited = new HashMap<>();

    /** ChunkProviderServer.loadChunk with a callback of a chunk neither loaded nor saved: it waits for the threads. */
    boolean defer(int cx, int cz, Runnable callback) {
        if (closed || world.getChunkProvider()
            .chunkExists(cx, cz) || saved(cx, cz)) {
            return false;
        }
        waited.computeIfAbsent(key(cx, cz), k -> new ArrayList<>(2))
            .add(callback);
        return true;
    }

    /** ChunkIOExecutor.dropQueuedChunkLoad: no longer waited for by this one. */
    void drop(int cx, int cz, Runnable callback) {
        List<Runnable> callbacks = waited.get(key(cx, cz));
        if (callbacks != null) {
            callbacks.remove(callback);
            if (callbacks.isEmpty()) {
                waited.remove(key(cx, cz));
            }
        }
    }

    private int serves;

    /** The columns no thread has begun, by where the players are now. */
    private void reorder() {
        List<Runnable> queue = new ArrayList<>();
        POOL.getQueue()
            .drainTo(queue);
        Map<Runnable, Long> keys = new java.util.IdentityHashMap<>();
        for (Map.Entry<Long, Column> e : columns.entrySet()) {
            keys.put(e.getValue(), e.getKey());
        }
        for (Runnable r : queue) {
            Long k = keys.get(r);
            if (k != null) {
                ((Column) r).distance = distance((int) (k >> 32), (int) (long) k);
            }
            POOL.execute(r);
        }
    }

    /** Puts ready chunks into the world, nearest first, until the deadline; at least one if any is ready. */
    void serve(long deadline) {
        if (waited.isEmpty() || closed) {
            return;
        }
        List<long[]> order = new ArrayList<>(waited.size());
        for (Long k : waited.keySet()) {
            order.add(new long[] { distance((int) (k >> 32), (int) (long) k), k });
        }
        order.sort((a, b) -> Long.compare(a[0], b[0]));
        if (serves++ % 20 == 0) {
            reorder();
        }
        // no room even for the nearest (many players far from each other): it is made here, so that none waits forever
        boolean full = false;
        begin: for (long[] o : order) {
            int cx = (int) (o[1] >> 32), cz = (int) o[1];
            for (int dz = -AROUND; dz <= AROUND; dz++) {
                for (int dx = -AROUND; dx <= AROUND; dx++) {
                    if (!begin(cx + dx, cz + dz)) {
                        full = o == order.get(0);
                        break begin;
                    }
                }
            }
        }
        for (long[] o : order) {
            int cx = (int) (o[1] >> 32), cz = (int) o[1];
            if (!(full && o == order.get(0)) && !readyAround(cx, cz)) {
                continue;
            }
            List<Runnable> callbacks = waited.remove(o[1]);
            if (callbacks == null) {
                continue;
            }
            ((WorldServer) world).theChunkProviderServer.loadChunk(cx, cz);
            for (Runnable callback : callbacks) {
                callback.run();
            }
            if (System.nanoTime() > deadline) {
                return;
            }
        }
    }

    /** The chunk and the eight next to it are loaded, saved or made: putting it in waits for nothing. */
    private boolean readyAround(int cx, int cz) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                Column column = columns.get(key(cx + dx, cz + dz));
                if (column != null ? !column.isDone() : !world.getChunkProvider()
                    .chunkExists(cx + dx, cz + dz) && !saved(cx + dx, cz + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The server's ticks (FML's bus): what is left of each goes to the chunks waited for. */
    public static final class Ticks {

        private static final long TICK = 50_000_000L, MARGIN = 5_000_000L, MOST = 25_000_000L, LEAST = 5_000_000L;
        private long start;

        @SubscribeEvent
        public void onTick(TickEvent.ServerTickEvent event) {
            long now = System.nanoTime();
            if (event.phase == TickEvent.Phase.START) {
                start = now;
                return;
            }
            long deadline = now + Math.max(LEAST, Math.min(MOST, TICK - (now - start) - MARGIN));
            for (WorldServer world : DimensionManager.getWorlds()) {
                ChunkProvider26 provider = ChunkProvider26.of(world);
                if (provider != null && provider.workers() != null) {
                    provider.workers()
                        .serve(deadline);
                }
            }
        }
    }

    /** The chunk is on the disk: it is loaded, not made. */
    private boolean saved(int cx, int cz) {
        IChunkLoader loader = ((WorldServer) world).theChunkProviderServer.currentChunkLoader;
        return loader instanceof AnvilChunkLoader anvil && anvil.chunkExists(world, cx, cz);
    }

    private int distance(int cx, int cz) {
        if (world.playerEntities.isEmpty()) {
            net.minecraft.util.ChunkCoordinates spawn = world.getSpawnPoint();
            return Math.max(Math.abs((spawn.posX >> 4) - cx), Math.abs((spawn.posZ >> 4) - cz));
        }
        int best = Integer.MAX_VALUE;
        for (Object o : world.playerEntities) {
            Entity p = (Entity) o;
            best = Math.min(best, Math.max(Math.abs((MathHelper.floor_double(p.posX) >> 4) - cx), Math.abs((MathHelper.floor_double(p.posZ) >> 4) - cz)));
        }
        return best;
    }

    /** The world is unloaded. */
    void close() {
        closed = true;
        for (Column column : columns.values()) {
            column.cancel(false);
            POOL.remove(column);
        }
        columns.clear();
        waited.clear();
    }
}
