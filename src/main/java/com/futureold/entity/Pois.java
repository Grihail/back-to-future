package com.futureold.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

import com.futureold.block.ModBlocks;
import com.futureold.content.Refs;
import com.futureold.trade.Trades;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * 26.3's PoiManager and PoiTypes of the villagers: the job sites (a profession's block: 1 ticket, valid within 1),
 * homes (a bed's head: 1, 1) and meeting points (a bell: 32, 6) of the loaded chunks, each with its free tickets. They
 * are found when a chunk loads and kept as blocks change (the world listener of block/Vibrations, and population), and
 * their tickets are kept with the chunk ("futureold:Pois": pos, type, free_tickets, 26.3's PoiRecord). A village is
 * where they are taken (sectionsToVillage: the sections, 16 cubed, that hold an occupied one, and the 6 about them).
 */
public final class Pois {

    /** PoiTypes.MEETING: a bell. */
    public static final int MEETING = 1000;
    /** PoiTypes.HOME: a bed's head. */
    public static final int HOME = 1001;

    /** Occupancy. */
    public enum Occupancy {
        HAS_SPACE, IS_OCCUPIED, ANY
    }

    /** A PoiRecord: where, of which type, its free tickets. */
    public static final class Poi {

        public final int x;
        public final int y;
        public final int z;
        public final int type;
        int freeTickets;

        Poi(int x, int y, int z, int type) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.type = type;
            this.freeTickets = maxTickets(type);
        }

        public boolean hasSpace() {
            return this.freeTickets > 0;
        }

        public boolean isOccupied() {
            return this.freeTickets != maxTickets(this.type);
        }

        boolean test(Occupancy o) {
            return o == Occupancy.ANY || o == Occupancy.HAS_SPACE && hasSpace()
                || o == Occupancy.IS_OCCUPIED && isOccupied();
        }

        /** BlockPos.distSqr of its block and a block. */
        public double distSqr(int bx, int by, int bz) {
            double dx = this.x - bx;
            double dy = this.y - by;
            double dz = this.z - bz;
            return dx * dx + dy * dy + dz * dz;
        }

        public int[] pos() {
            return new int[] { this.x, this.y, this.z };
        }
    }

    private static final Map<World, Map<Long, List<Poi>>> WORLDS = new WeakHashMap<>();
    /** The tickets read with a chunk, until it is scanned. */
    private static final Map<World, Map<Long, NBTTagList>> SAVED = new WeakHashMap<>();
    /** The places of chunks unloading (1.7.10 unloads a chunk, then saves it). */
    private static final Map<World, Map<Long, List<Poi>>> UNLOADING = new WeakHashMap<>();
    private static Map<Block, Boolean> blocks;

    private Pois() {}

    /** PoiType.maxTickets. */
    public static int maxTickets(int type) {
        return type == MEETING ? 32 : 1;
    }

    /** PoiType.validRange. */
    public static int validRange(int type) {
        return type == MEETING ? 6 : 1;
    }

    /** A job site's type (its profession), not a home nor a meeting point. */
    public static boolean isJobSite(int type) {
        return type >= 0 && type < MEETING;
    }

    private static String typeName(int type) {
        return "minecraft:" + (type == MEETING ? "meeting" : type == HOME ? "home" : Trades.profession(type).id);
    }

    /** The type of 26.3's point of interest type (a profession's, home, meeting), or -1. */
    public static int typeOf(String name) {
        String n = name.substring(name.indexOf(':') + 1);
        if ("meeting".equals(n)) {
            return MEETING;
        }
        if ("home".equals(n)) {
            return HOME;
        }
        return Trades.profession(n);
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    /** The blocks that may be places (any meta; which, the type's test says). */
    private static Map<Block, Boolean> blocks() {
        if (blocks == null) {
            Map<Block, Boolean> m = new IdentityHashMap<>();
            for (Trades.Profession p : Trades.data().professions) {
                for (String ref : p.job_sites) {
                    Block b = Refs.block(ref);
                    if (b != null) {
                        m.put(b, Boolean.TRUE);
                    }
                }
            }
            Block bell = ModBlocks.get("bell");
            if (bell != null) {
                m.put(bell, Boolean.TRUE);
            }
            for (Object o : Block.blockRegistry) {
                // PoiTypes.HOME: the tag beds, which the straw bed is not in
                if (o instanceof BlockBed && !(o instanceof com.futureold.block.BlockStrawBed)) {
                    m.put((Block) o, Boolean.TRUE);
                }
            }
            blocks = m;
        }
        return blocks;
    }

    /** The type of the place the block there is (a profession, MEETING, HOME), or -1. */
    public static int typeAt(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (!blocks().containsKey(b)) {
            return -1;
        }
        if (b instanceof BlockBed) {
            return BlockBed.isBlockHeadOfBed(world.getBlockMetadata(x, y, z)) ? HOME : -1;
        }
        if (b == ModBlocks.get("bell")) {
            return MEETING;
        }
        List<Trades.Profession> ps = Trades.data().professions;
        for (int i = 0; i < ps.size(); i++) {
            if (!ps.get(i).job_sites.isEmpty() && ModBlocks.isAnyBlock(ps.get(i).job_sites, world, x, y, z)) {
                return i;
            }
        }
        return -1;
    }

    private static Map<Long, List<Poi>> of(World world) {
        return WORLDS.computeIfAbsent(world, w -> new HashMap<>());
    }

    /**
     * Whether a section's raw id arrays may be read. EndlessIDs (its block module) keeps the ids elsewhere and throws
     * from {@code getBlockLSBArray}, so with it the scan goes by the block of each position.
     */
    private static final boolean RAW_IDS = !cpw.mods.fml.common.Loader.isModLoaded("endlessids")
        && !cpw.mods.fml.common.Loader.isModLoaded("endlessids_blockitem");

    private static boolean[] ids;

    /** {@link #blocks()} by block id. */
    private static boolean[] ids() {
        if (ids == null) {
            boolean[] a = new boolean[4096];
            for (Block b : blocks().keySet()) {
                int id = Block.getIdFromBlock(b);
                if (id >= 0 && id < a.length) {
                    a[id] = true;
                }
            }
            ids = a;
        }
        return ids;
    }

    private static void add(World world, Chunk chunk, List<Poi> found, int x, int y, int z) {
        int wx = chunk.xPosition * 16 + x;
        int wz = chunk.zPosition * 16 + z;
        int t = typeAt(world, wx, y, wz);
        if (t >= 0) {
            found.add(new Poi(wx, y, wz, t));
        }
    }

    private static void scan(World world, Chunk chunk) {
        if (com.futureold.compat.Height.isCubic(world)) {
            restoreCubic(world, chunk.xPosition, chunk.zPosition);
            return;
        }
        List<Poi> found = new ArrayList<>();
        Map<Block, Boolean> bs = blocks();
        for (ExtendedBlockStorage s : chunk.getBlockStorageArray()) {
            if (s == null || s.isEmpty()) {
                continue;
            }
            int baseY = s.getYLocation();
            byte[] lsb = RAW_IDS ? s.getBlockLSBArray() : null;
            if (lsb == null || lsb.length != 4096) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            if (bs.containsKey(s.getBlockByExtId(x, y, z))) {
                                add(world, chunk, found, x, baseY + y, z);
                            }
                        }
                    }
                }
                continue;
            }
            // the section's raw ids (a chunk load scans 24 sections: by the block of each position it was 0.4 ms)
            boolean[] ids = ids();
            net.minecraft.world.chunk.NibbleArray msb = s.getBlockMSBArray();
            for (int i = 0; i < 4096; i++) {
                int x = i & 15, z = i >> 4 & 15, y = i >> 8;
                int id = lsb[i] & 255;
                if (msb != null) {
                    id |= msb.get(x, y, z) << 8;
                }
                if (id < ids.length && ids[id]) {
                    add(world, chunk, found, x, baseY + y, z);
                }
            }
        }
        long k = key(chunk.xPosition, chunk.zPosition);
        // the tickets kept: of the places of before (a population's scan), or of the chunk's save
        List<Poi> old = of(world).get(k);
        if (old != null) {
            for (Poi o : old) {
                for (Poi p : found) {
                    if (p.x == o.x && p.y == o.y && p.z == o.z && p.type == o.type) {
                        p.freeTickets = o.freeTickets;
                    }
                }
            }
        } else {
            Map<Long, NBTTagList> saved = SAVED.get(world);
            NBTTagList list = saved == null ? null : saved.remove(k);
            if (list != null) {
                for (int i = 0; i < list.tagCount(); i++) {
                    NBTTagCompound t = list.getCompoundTagAt(i);
                    int[] pos = t.getIntArray("pos");
                    int type = typeOf(t.getString("type"));
                    for (Poi p : found) {
                        if (pos.length == 3 && p.x == pos[0] && p.y == pos[1] && p.z == pos[2] && p.type == type) {
                            p.freeTickets = Math.max(0, Math.min(t.getInteger("free_tickets"), maxTickets(type)));
                        }
                    }
                }
            }
        }
        if (found.isEmpty()) {
            of(world).remove(k);
        } else {
            of(world).put(k, found);
        }
    }

    /**
     * An ExtendedHeight cubic world: its column shows other mods only 0…255, so its places are found by cube
     * ({@link #scanCube}). The column's saved places are taken as they were until their cube is loaded and scanned.
     */
    private static void restoreCubic(World world, int cx, int cz) {
        long k = key(cx, cz);
        Map<Long, NBTTagList> saved = SAVED.get(world);
        NBTTagList list = saved == null ? null : saved.remove(k);
        if (list == null || of(world).containsKey(k)) {
            return;
        }
        List<Poi> found = new ArrayList<>();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            int[] pos = t.getIntArray("pos");
            int type = typeOf(t.getString("type"));
            if (pos.length == 3 && type >= 0) {
                Poi p = new Poi(pos[0], pos[1], pos[2], type);
                p.freeTickets = Math.max(0, Math.min(t.getInteger("free_tickets"), maxTickets(type)));
                found.add(p);
            }
        }
        if (!found.isEmpty()) {
            of(world).put(k, found);
        }
    }

    /**
     * A cube of an ExtendedHeight cubic world loaded (compat/HeightEvents): its places found, as a chunk's in another
     * world; those of before within it keep their tickets.
     */
    public static void scanCube(World world, int cx, int cy, int cz) {
        if (world.isRemote) {
            return;
        }
        Map<Block, Boolean> bs = blocks();
        int x0 = cx << 4;
        int y0 = cy << 4;
        int z0 = cz << 4;
        List<Poi> found = new ArrayList<>();
        for (int y = y0; y < y0 + 16; y++) {
            for (int z = z0; z < z0 + 16; z++) {
                for (int x = x0; x < x0 + 16; x++) {
                    if (bs.containsKey(world.getBlock(x, y, z))) {
                        int t = typeAt(world, x, y, z);
                        if (t >= 0) {
                            found.add(new Poi(x, y, z, t));
                        }
                    }
                }
            }
        }
        long k = key(cx, cz);
        List<Poi> list = of(world).get(k);
        if (list != null) {
            for (java.util.Iterator<Poi> it = list.iterator(); it.hasNext();) {
                Poi o = it.next();
                if (o.y >> 4 != cy) {
                    continue;
                }
                for (Poi p : found) {
                    if (p.x == o.x && p.y == o.y && p.z == o.z && p.type == o.type) {
                        p.freeTickets = o.freeTickets;
                    }
                }
                it.remove();
            }
        }
        if (found.isEmpty()) {
            if (list != null && list.isEmpty()) {
                of(world).remove(k);
            }
            return;
        }
        if (list == null) {
            of(world).put(k, found);
        } else {
            list.addAll(found);
        }
    }

    /** The place there, or null. */
    public static Poi get(World world, int x, int y, int z) {
        Map<Long, List<Poi>> w = WORLDS.get(world);
        List<Poi> list = w == null ? null : w.get(key(x >> 4, z >> 4));
        if (list != null) {
            for (Poi p : list) {
                if (p.x == x && p.y == y && p.z == z) {
                    return p;
                }
            }
        }
        return null;
    }

    /** exists: a place there of a type the test takes. */
    public static boolean exists(World world, int x, int y, int z, IntPredicate type) {
        Poi p = get(world, x, y, z);
        return p != null && type.test(p.type);
    }

    /** A block changed: a place there is added, changed or gone (PoiManager.checkConsistencyWithBlocks). */
    public static void blockChanged(World world, int x, int y, int z) {
        if (world.isRemote) {
            return;
        }
        Map<Long, List<Poi>> w = WORLDS.get(world);
        if (w == null) {
            return;
        }
        int type = typeAt(world, x, y, z);
        Poi old = get(world, x, y, z);
        if (old != null && old.type == type) {
            return;
        }
        long k = key(x >> 4, z >> 4);
        List<Poi> list = w.get(k);
        if (old != null) {
            list.remove(old);
            if (list.isEmpty()) {
                w.remove(k);
            }
        }
        if (type >= 0) {
            w.computeIfAbsent(k, kk -> new ArrayList<>())
                .add(new Poi(x, y, z, type));
        }
    }

    // ------------------------------------------------------------------ tickets

    /** take (acquireTicket): one of its tickets, if free. */
    public static boolean take(Poi p) {
        if (p.freeTickets <= 0) {
            return false;
        }
        p.freeTickets--;
        return true;
    }

    /** release (releaseTicket) of the place there. */
    public static boolean release(World world, int x, int y, int z) {
        Poi p = get(world, x, y, z);
        if (p == null || p.freeTickets >= maxTickets(p.type)) {
            return false;
        }
        p.freeTickets++;
        return true;
    }

    // ------------------------------------------------------------------ finding

    /** getInRange: those of the types and occupancy within the distance (block to block). */
    public static List<Poi> inRange(World world, int bx, int by, int bz, int distance, IntPredicate type,
        Occupancy occupancy) {
        Map<Long, List<Poi>> w = WORLDS.get(world);
        if (w == null || w.isEmpty()) {
            return Collections.emptyList();
        }
        List<Poi> out = new ArrayList<>();
        int r = (distance >> 4) + 1;
        double max = (double) distance * distance;
        for (int cx = (bx >> 4) - r; cx <= (bx >> 4) + r; cx++) {
            for (int cz = (bz >> 4) - r; cz <= (bz >> 4) + r; cz++) {
                List<Poi> list = w.get(key(cx, cz));
                if (list == null) {
                    continue;
                }
                for (Poi p : list) {
                    if (type.test(p.type) && p.distSqr(bx, by, bz) <= max && p.test(occupancy)) {
                        out.add(p);
                    }
                }
            }
        }
        return out;
    }

    /** findAllClosestFirstWithType: closest first, those the position test takes. */
    public static List<Poi> findAllClosestFirst(World world, int bx, int by, int bz, int distance, IntPredicate type,
        Predicate<Poi> pos, Occupancy occupancy) {
        List<Poi> out = new ArrayList<>();
        for (Poi p : inRange(world, bx, by, bz, distance, type, occupancy)) {
            if (pos.test(p)) {
                out.add(p);
            }
        }
        out.sort(Comparator.comparingDouble(p -> p.distSqr(bx, by, bz)));
        return out;
    }

    /** findClosest. */
    public static Poi findClosest(World world, int bx, int by, int bz, int distance, IntPredicate type,
        Occupancy occupancy) {
        List<Poi> all = findAllClosestFirst(world, bx, by, bz, distance, type, p -> true, occupancy);
        return all.isEmpty() ? null : all.get(0);
    }

    /** find: one of them (the first of its chunk's). */
    public static Poi find(World world, int bx, int by, int bz, int distance, IntPredicate type, Predicate<Poi> pos,
        Occupancy occupancy) {
        for (Poi p : inRange(world, bx, by, bz, distance, type, occupancy)) {
            if (pos.test(p)) {
                return p;
            }
        }
        return null;
    }

    /** getRandom: one of them at random. */
    public static Poi getRandom(World world, int bx, int by, int bz, int distance, IntPredicate type,
        Occupancy occupancy, Random random) {
        List<Poi> all = inRange(world, bx, by, bz, distance, type, occupancy);
        return all.isEmpty() ? null : all.get(random.nextInt(all.size()));
    }

    /** take(type, pos test, pos, distance): the closest free one the test takes, its ticket taken; or null. */
    public static Poi take(World world, int bx, int by, int bz, int distance, IntPredicate type, Predicate<Poi> pos) {
        for (Poi p : findAllClosestFirst(world, bx, by, bz, distance, type, pos, Occupancy.HAS_SPACE)) {
            if (take(p)) {
                return p;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ villages

    /**
     * sectionsToVillage: how many sections (each way, diagonals too) from one holding a place of the village (any of
     * these types) that is taken; 7 for none within 6.
     */
    public static int sectionsToVillage(World world, int sx, int sy, int sz) {
        Map<Long, List<Poi>> w = WORLDS.get(world);
        if (w == null || w.isEmpty()) {
            return 7;
        }
        int best = 7;
        for (int cx = sx - 6; cx <= sx + 6; cx++) {
            for (int cz = sz - 6; cz <= sz + 6; cz++) {
                List<Poi> list = w.get(key(cx, cz));
                if (list == null) {
                    continue;
                }
                for (Poi p : list) {
                    if (p.isOccupied()) {
                        int d = Math.max(Math.abs(cx - sx), Math.max(Math.abs((p.y >> 4) - sy), Math.abs(cz - sz)));
                        if (d < best) {
                            best = d;
                        }
                    }
                }
            }
        }
        return best;
    }

    /** ServerLevel.isVillage: within a section of the village. */
    public static boolean isVillage(World world, int x, int y, int z) {
        return sectionsToVillage(world, x >> 4, y >> 4, z >> 4) <= 1;
    }

    // ------------------------------------------------------------------ events

    public static final class Events {

        @SubscribeEvent
        public void onChunkDataLoad(ChunkDataEvent.Load event) {
            World world = event.world;
            if (world == null || world.isRemote) {
                return;
            }
            NBTTagCompound level = event.getData()
                .getCompoundTag("Level");
            if (level.hasKey("futureold:Pois", 9)) {
                SAVED.computeIfAbsent(world, w -> new HashMap<>())
                    .put(
                        key(event.getChunk().xPosition, event.getChunk().zPosition),
                        level.getTagList("futureold:Pois", 10));
            }
        }

        @SubscribeEvent
        public void onChunkDataSave(ChunkDataEvent.Save event) {
            World world = event.world;
            if (world == null || world.isRemote) {
                return;
            }
            long k = key(event.getChunk().xPosition, event.getChunk().zPosition);
            Map<Long, List<Poi>> w = WORLDS.get(world);
            List<Poi> list = w == null ? null : w.get(k);
            Map<Long, List<Poi>> u = UNLOADING.get(world);
            if (u != null && u.containsKey(k)) {
                list = u.remove(k);
            }
            if (list == null || list.isEmpty()) {
                return;
            }
            NBTTagList out = new NBTTagList();
            for (Poi p : list) {
                NBTTagCompound t = new NBTTagCompound();
                t.setIntArray("pos", p.pos());
                t.setString("type", typeName(p.type));
                t.setInteger("free_tickets", p.freeTickets);
                out.appendTag(t);
            }
            event.getData()
                .getCompoundTag("Level")
                .setTag("futureold:Pois", out);
        }

        @SubscribeEvent
        public void onChunkLoad(ChunkEvent.Load event) {
            if (!event.world.isRemote) {
                scan(event.world, event.getChunk());
            }
        }

        /** A chunk populated (structures are set where the world does not tell its listeners yet): found again. */
        @SubscribeEvent
        public void onPopulated(net.minecraftforge.event.terraingen.PopulateChunkEvent.Post event) {
            World world = event.world;
            // a chunk of 26.3 comes whole, found as it is loaded (its populate puts nothing: worldgen/platform)
            if (world.isRemote || com.futureold.worldgen.platform.Biomes3D.has26(world)) {
                return;
            }
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    int cx = event.chunkX + dx;
                    int cz = event.chunkZ + dz;
                    if (world.getChunkProvider()
                        .chunkExists(cx, cz)) {
                        scan(world, world.getChunkFromChunkCoords(cx, cz));
                    }
                }
            }
        }

        @SubscribeEvent
        public void onChunkUnload(ChunkEvent.Unload event) {
            if (!event.world.isRemote) {
                Map<Long, List<Poi>> w = WORLDS.get(event.world);
                if (w != null) {
                    long k = key(event.getChunk().xPosition, event.getChunk().zPosition);
                    List<Poi> list = w.remove(k);
                    if (list != null) {
                        UNLOADING.computeIfAbsent(event.world, x -> new HashMap<>())
                            .put(k, list);
                    }
                }
            }
        }

        @SubscribeEvent
        public void onWorldUnload(WorldEvent.Unload event) {
            WORLDS.remove(event.world);
            SAVED.remove(event.world);
            UNLOADING.remove(event.world);
        }
    }
}
