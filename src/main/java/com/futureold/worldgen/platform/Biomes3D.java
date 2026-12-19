package com.futureold.worldgen.platform;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.WorldProviderHell;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.event.world.WorldEvent;

import com.futureold.compat.ChunkBiomes;
import com.futureold.network.SignNet;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.world.level.biome.Biome;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * 26.3's biomes of a world "Default (26.3)" — its overworld, Nether and End ({@link #has26}) — in three dimensions, as
 * 26.3's chunks keep them: one a quart (4×4×4 blocks, 64 a section; index section << 6 | x << 4 | y << 2 | z, as
 * ChunkAccess, over the overworld's −64…319: the Nether's and the End's are the same at every height), as the 1.7.10
 * ids of their {@link LegacyBiome}s. They are the mod's and the player's: the chunks' biome arrays hold their vanilla
 * pairs for vanilla and the other mods ({@link VanillaBiomes}, docs/world-compat.md), and the mod reads 26.3's here
 * ({@link #point}, {@link #column}). The generator gives them ({@link ChunkProvider26}), the chunk keeps them (tag
 * {@value #TAG} of its Level; a chunk made before has them anew from 26.3's biome source), each client watching the
 * chunk gets them (SignNet.Biomes3DMsg), and ExtendedHeight asks them as the biome at a point ({@link WorldType26}'s
 * IBiomeAtProvider, the Nether's and the End's {@link Dimensions}: grass and foliage colors, sky, weather,
 * F3).
 * <p>
 * Not as 26.3: a point's biome is its quart's, without BiomeManager's fuzzy zoom (the client has no seed).
 * <p>
 * The quarts are 26.3's heights: a world kept above them (com.futureold.compat.Height.shift) is asked at its own y,
 * taken down by the shift here.
 */
public final class Biomes3D {

    public static final String TAG = "futureold:Biomes3D";
    private static final int MIN_Y = WorldType26.MIN_Y;
    private static final int SECTIONS = (WorldType26.MAX_Y + 1 - MIN_Y) >> 4;
    public static final int SIZE = SECTIONS << 6;

    /** The server's dimensions of worlds "Default (26.3)": chunk → quarts. */
    private static final Map<Integer, Map<Long, byte[]>> SERVER = new ConcurrentHashMap<>();
    /** The client's world (one dimension at a time). */
    private static final Map<Long, byte[]> CLIENT = new ConcurrentHashMap<>();

    /** The client's world's Height.shift (its render cache has no world): set as it loads (Events). */
    private static volatile int clientShift;

    /** The chunk asked last on each side (asked for every block's colors: no map lookup each time). */
    private static volatile Last lastClient, lastServer;

    private static final class Last {

        final Map<Long, byte[]> map;
        final long key;
        final byte[] quarts;

        Last(Map<Long, byte[]> map, long key, byte[] quarts) {
            this.map = map;
            this.key = key;
            this.quarts = quarts;
        }
    }

    private Biomes3D() {}

    public static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    /** The overworld of a world "Default (26.3)" (both sides). */
    public static boolean is26(World world) {
        return isType26(world) && world.provider.dimensionId == 0;
    }

    /**
     * A dimension of a world "Default (26.3)" that 26.3 generates (both sides): its overworld, Nether and End
     * (ChunkProvider26.forDimension).
     */
    public static boolean has26(World world) {
        return isType26(world) && (world.provider.dimensionId == 0 || world.provider instanceof WorldProviderHell
            || world.provider instanceof WorldProviderEnd);
    }

    private static boolean isType26(World world) {
        return world != null && world.provider != null && WorldTypes26.is26(world);
    }

    private static int index(int x, int y, int z) {
        y = Math.max(MIN_Y, Math.min(WorldType26.MAX_Y, y));
        return (y - MIN_Y) >> 4 << 6 | (x >> 2 & 3) << 4 | (y >> 2 & 3) << 2 | (z >> 2 & 3);
    }

    private static Map<Long, byte[]> server(World world) {
        return SERVER.computeIfAbsent(world.provider.dimensionId, d -> new ConcurrentHashMap<>());
    }

    /** The quarts of a chunk of the world, or null when not known. */
    public static byte[] quartsOf(World world, int cx, int cz) {
        Map<Long, byte[]> map = world.isRemote ? CLIENT : server(world);
        return map.get(key(cx, cz));
    }

    /**
     * 26.3's biome at a block of a dimension of a world "Default (26.3)": its quart's; the server's chunk not known yet
     * from 26.3's biome source; null when not known (the client's, before its quarts come) or in another world.
     */
    public static BiomeGenBase at(World world, int x, int y, int z) {
        if (!has26(world)) {
            return null;
        }
        y = com.futureold.compat.Height.to26(world, y);
        long k = key(x >> 4, z >> 4);
        boolean client = world.isRemote;
        Map<Long, byte[]> map = client ? CLIENT : server(world);
        Last last = client ? lastClient : lastServer;
        byte[] q;
        if (last != null && last.map == map && last.key == k) {
            q = last.quarts;
        } else {
            q = map.get(k);
            if (q == null) {
                return client ? null : computed(world, x, y, z);
            }
            if (client) {
                lastClient = new Last(map, k, q);
            } else {
                lastServer = new Last(map, k, q);
            }
        }
        return BiomeGenBase.getBiomeGenArray()[q[index(x, y, z)] & 255];
    }

    /** The server's biome at a block (26.3's y) from 26.3's source (the overworld's noise biome there), or null. */
    private static BiomeGenBase computed(World world, int x, int y, int z) {
        Terrain26 terrain = Locate26.terrain(world);
        if (terrain == null) {
            return null;
        }
        if (terrain.dimension() != Terrain26.Dimension.OVERWORLD) {
            return terrain.columnBiome(x, z);
        }
        return LegacyBiome.byId(id(terrain.uncachedNoiseBiome(x >> 2, y >> 2, z >> 2)));
    }

    /**
     * 26.3's biome at a point of any block access (a world, or the client's render cache of one): in a dimension of a
     * world "Default (26.3)" the point's ({@link #at}), else the column's. For the mod's own code: in a world "Default
     * (26.3)" the column's biome (world.getBiomeGenForCoords) is the vanilla pair other mods see.
     */
    public static BiomeGenBase point(IBlockAccess access, int x, int y, int z) {
        BiomeGenBase b;
        if (access instanceof World world) {
            b = at(world, x, y, z);
        } else {
            // a render cache is the client's
            byte[] q = CLIENT.get(key(x >> 4, z >> 4));
            b = q == null ? null : BiomeGenBase.getBiomeGenArray()[q[index(x, y - clientShift, z)] & 255];
        }
        if (b != null) {
            return b;
        }
        if (access instanceof World world) {
            return world.getBiomeGenForCoords(x, z);
        }
        // IBlockAccess.getBiomeGenForCoords is client-only: a server's ChunkCache (paths) has no such method
        if (access instanceof net.minecraft.world.ChunkCache cache) {
            return ((com.futureold.mixins.early.AccessorChunkCache) cache).futureold$world()
                .getBiomeGenForCoords(x, z);
        }
        return access.getBiomeGenForCoords(x, z);
    }

    /**
     * 26.3's biome of a column of a dimension of a world "Default (26.3)" (the server's: its generator's
     * {@link Terrain26#columnBiome}, loaded or not; the client's: at its top block), else the column's.
     */
    public static BiomeGenBase column(World world, int x, int z) {
        if (has26(world)) {
            Terrain26 terrain = world.isRemote ? null : Locate26.terrain(world);
            if (terrain != null) {
                LegacyBiome b = terrain.columnBiome(x, z);
                if (b != null) {
                    return b;
                }
            } else if (world.getChunkProvider()
                .chunkExists(x >> 4, z >> 4)) {
                return point(world, x, world.getHeightValue(x, z) - 1, z);
            }
        }
        return world.getBiomeGenForCoords(x, z);
    }

    // ------------------------------------------------------------------ making them

    /** The 1.7.10 id of a 26.3 biome (plains for one not in the mod). */
    public static byte id(Holder<Biome> biome) {
        LegacyBiome b = LegacyBiome.of(biome.getRegisteredName());
        return (byte) (b == null ? BiomeGenBase.plains.biomeID : b.biomeID);
    }

    /** A chunk's quarts from a 26.3 biome of quart coordinates (the chunk's own, or the biome source's). */
    public static byte[] quarts(int cx, int cz, QuartBiomes biomes) {
        byte[] q = new byte[SIZE];
        for (int s = 0; s < SECTIONS; s++) {
            int qy0 = (MIN_Y >> 2) + (s << 2);
            for (int x = 0; x < 4; x++) {
                for (int y = 0; y < 4; y++) {
                    for (int z = 0; z < 4; z++) {
                        q[s << 6 | x << 4 | y << 2 | z] = id(biomes.get((cx << 2) + x, qy0 + y, (cz << 2) + z));
                    }
                }
            }
        }
        return q;
    }

    /** A chunk's quarts of a dimension whose biomes read no height (the Nether, the End): its quart columns'. */
    public static byte[] flat(int cx, int cz, Terrain26 terrain) {
        byte[] columns = new byte[16];
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) {
                columns[x << 2 | z] = (byte) terrain.columnBiomeId((cx << 2) + x, (cz << 2) + z);
            }
        }
        byte[] q = new byte[SIZE];
        for (int i = 0; i < SIZE; i++) {
            q[i] = columns[(i >> 4 & 3) << 2 | i & 3];
        }
        return q;
    }

    public interface QuartBiomes {

        Holder<Biome> get(int quartX, int quartY, int quartZ);
    }

    /** The generator made a chunk (it is assembled): kept until it is saved unloaded. */
    static void generated(World world, int cx, int cz, byte[] q) {
        server(world).put(key(cx, cz), q);
        lastServer = null;
    }

    // ------------------------------------------------------------------ the Nether and the End

    /**
     * ExtendedHeight's biome at a point of the Nether and the End (pre-init, both sides; with the mod: its classes are
     * loaded only then): 26.3's of a world "Default (26.3)", else the column's. The overworld's is the world type's
     * (WorldType26).
     */
    public static final class Dimensions {

        private Dimensions() {}

        public static void register() {
            io.github.extendedheight.api.IBiomeAtProvider provider = (world, x, y, z, column) -> at(world, x, y, z);
            io.github.extendedheight.api.gen.DimensionProviders.registerBiomeAt(-1, provider);
            io.github.extendedheight.api.gen.DimensionProviders.registerBiomeAt(1, provider);
        }
    }

    // ------------------------------------------------------------------ the client

    /** A chunk's quarts arrived (the client's main thread): the chunk drawn again in 26.3's colors. */
    public static void received(World world, int cx, int cz, byte[] q) {
        if (q.length != SIZE) {
            return;
        }
        CLIENT.put(key(cx, cz), q);
        lastClient = null;
        if (world == null || !world.getChunkProvider()
            .chunkExists(cx, cz)) {
            return;
        }
        world.markBlockRangeForRenderUpdate(
            cx << 4,
            com.futureold.compat.Height.minY(world),
            cz << 4,
            (cx << 4) + 15,
            com.futureold.compat.Height.maxY(world),
            (cz << 4) + 15);
    }

    // ------------------------------------------------------------------ events

    public static final class Events {

        /** A world's shift (both sides): the client's for its render cache, the overworld's for its biomes' temperature. */
        @SubscribeEvent
        public void onWorldLoad(WorldEvent.Load event) {
            com.futureold.compat.Height.overworldLoaded(event.world);
            if (event.world.isRemote) {
                clientShift = com.futureold.compat.Height.shift(event.world);
            }
        }

        @SubscribeEvent
        public void onDataLoad(ChunkDataEvent.Load event) {
            World world = event.world;
            if (world == null || world.isRemote || !has26(world)) {
                return;
            }
            Chunk chunk = event.getChunk();
            NBTTagCompound level = event.getData()
                .getCompoundTag("Level");
            Terrain26 terrain = Locate26.terrain(world);
            byte[] q;
            if (level.hasKey(TAG, 7) && level.getByteArray(TAG).length == SIZE) {
                q = level.getByteArray(TAG);
            } else if (terrain != null) {
                // made before the biomes: 26.3's biome source gives them
                q = terrain.dimension() == Terrain26.Dimension.OVERWORLD
                    ? quarts(chunk.xPosition, chunk.zPosition, terrain::uncachedNoiseBiome)
                    : flat(chunk.xPosition, chunk.zPosition, terrain);
                chunk.setChunkModified();
            } else {
                return;
            }
            server(world).put(key(chunk.xPosition, chunk.zPosition), q);
            lastServer = null;
            if (terrain != null && !vanillaColumns(chunk)) {
                // made when the columns were 26.3's biomes (ids 174 and up): their vanilla pairs, as the chunk manager
                int[] columns = new int[256];
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        columns[z << 4 | x] = terrain
                            .vanillaBiome((chunk.xPosition << 4) + x >> 2, (chunk.zPosition << 4) + z >> 2).biomeID;
                    }
                }
                ChunkBiomes.set(chunk, columns);
                chunk.setChunkModified();
            }
        }

        /** No column of the chunk's array is a biome of 26.3. */
        private static boolean vanillaColumns(Chunk chunk) {
            for (int b : ChunkBiomes.ids(chunk)) {
                if (b < 256 && LegacyBiome.byId(b) != null) {
                    return false;
                }
            }
            return true;
        }

        @SubscribeEvent
        public void onDataSave(ChunkDataEvent.Save event) {
            World world = event.world;
            if (world == null || world.isRemote || !has26(world)) {
                return;
            }
            Chunk chunk = event.getChunk();
            long k = key(chunk.xPosition, chunk.zPosition);
            Map<Long, byte[]> map = server(world);
            byte[] q = map.get(k);
            if (q != null) {
                event.getData()
                    .getCompoundTag("Level")
                    .setByteArray(TAG, q);
                // saved as it unloads (1.7.10 unloads, then saves)
                if (!chunk.isChunkLoaded) {
                    map.remove(k);
                    lastServer = null;
                }
            }
        }

        @SubscribeEvent
        public void onWatch(ChunkWatchEvent.Watch event) {
            EntityPlayerMP player = event.player;
            if (!has26(player.worldObj)) {
                return;
            }
            byte[] q = server(player.worldObj).get(key(event.chunk.chunkXPos, event.chunk.chunkZPos));
            if (q != null) {
                SignNet.sendBiomes3D(player, event.chunk.chunkXPos, event.chunk.chunkZPos, q);
            }
        }

        @SubscribeEvent
        public void onUnload(ChunkEvent.Unload event) {
            if (event.world.isRemote && has26(event.world)) {
                CLIENT.remove(key(event.getChunk().xPosition, event.getChunk().zPosition));
                lastClient = null;
            }
        }

        @SubscribeEvent
        public void onWorldUnload(WorldEvent.Unload event) {
            if (event.world.isRemote) {
                CLIENT.clear();
                lastClient = null;
            } else if (event.world instanceof WorldServer && has26(event.world)) {
                SERVER.remove(event.world.provider.dimensionId);
                lastServer = null;
            }
        }
    }
}
