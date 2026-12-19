package com.futureold.worldgen.platform;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.IProgressUpdate;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;

import com.futureold.waterlog.Waterlog;
import com.futureold.worldgen.tags.FluidTags;
import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;

/**
 * The chunk generator of the worlds of 26.4 ({@link WorldTypes26}): 26.4's chunk ({@link Terrain26}) written into
 * 1.7.10's sections as the mod's blocks ({@link LegacyStates}). This class needs no other mod: it makes the chunks in its
 * own worker threads ({@link ChunkWorkers}) and lights them itself ({@link FirstLight}): a world of 0…255
 * ({@link NormalType26}), its Nether and End. A world of 26.4's height and its dimensions are ExtendedHeight's to make
 * and light ({@link ParallelChunkProvider26}).
 * <p>
 * 26.4 makes a chunk whole (its noise is sampled for the column); the sections are asked for one by one, in one thread:
 * the column's chunk is kept from {@link #column} until its last section is written (made again if a section comes
 * alone, the same chunk: it is a function of the seed and position).
 * <p>
 * A 26.3 block holding water (seagrass, kelp, a block with waterlogged=true: its fluid state is water) holds it in
 * 1.7.10 beside the block ({@link Waterlog}): the positions are kept while the sections are written and the water is
 * put into the chunk when it is assembled ({@link #assembled}). A block that is not in the mod
 * (air in 1.7.10) leaves its water; one that cannot hold water stays dry.
 * <p>
 * The fluids 26.3 marks for post processing (an aquifer's or a carver's water with room to flow, a fluid a feature
 * asked a tick for) are ticked when the chunk is loaded, as LevelChunk.postProcessGeneration does ({@link Wake}). They
 * are written still; on the chunk's load a fluid that can flow (or touches the other fluid) becomes 1.7.10's flowing one
 * with its tick, as BlockStaticLiquid.setNotStationary does. A source 26.3 ticks with nowhere to go stays as it is; in
 * 1.7.10 a flowing one turns still on its tick, a block change every one of them sent to the clients, whose light it
 * then rechecks (hundreds a chunk: a flight over new land froze the client).
 */
public class ChunkProvider26 implements IChunkProvider {

    static {
        // as 26.3's Bootstrap: the registries (with Fluids and Blocks) before anything naming a block
        com.futureold.worldgen.core.registries.BuiltInRegistries.bootstrap();
    }

    protected final World world;
    protected final Terrain26 terrain;
    /**
     * How far above 26.3's y the world keeps the blocks (com.futureold.compat.Height.shift: 64 in the overworld of a
     * world kept at 0…383, else 0), a multiple of 16. 26.3's chunk, its structures and their positions are 26.3's; what
     * goes into the world is moved up by it: the sections, and the positions kept for the chunk (keyed by the world's
     * section y once written), its mobs and tile entities.
     */
    protected final int shift;
    private final Decorations26 decorations;
    private final Map<Long, ChunkAccess> columns = new ConcurrentHashMap<>();
    /** Per column, per section y: the waterlogged positions written (x | z << 4 | y << 8, local), until assembled. */
    private final Map<Long, Map<Integer, int[]>> waterlogged = new ConcurrentHashMap<>();
    private static final LegacyStates.Legacy WATER = LegacyStates.of(Blocks.WATER.defaultBlockState());
    /*
     * What generation leaves to do when a chunk is in the world: the fluids to tick (toWake), the blocks to light
     * (toLight), the mobs to put in (entities). The worker threads write it per column (made*), and it becomes the
     * chunk's only when the column is assembled into the chunk (assembled): a column is made again for
     * a chunk already saved too (aheadOf hands the worker threads the chunks not loaded, saved ones among them), whose
     * mobs then went into the world again on its load. What is left of it when a chunk is saved goes with the chunk
     * (Wake: its tags futureold:ToWake, ToLight, Entities26) and is done after it is loaded.
     */
    /** Per column, per section y: the fluids to tick on load (x | z << 4 | y << 8, local), until loaded. */
    private final Map<Long, Map<Integer, int[]>> toWake = new ConcurrentHashMap<>();
    private final Map<Long, Map<Integer, int[]>> madeWake = new ConcurrentHashMap<>();
    /**
     * Per column, per section y: the blocks whose light is by their meta (x | z << 4 | y << 8, local), until lit. The
     * library's first light of a column takes a block's light without its meta (Block.getLightValue(): a lit copper
     * bulb, a trial spawner, a vault give none there), so they are lit again when the chunks around are in the world.
     */
    private final Map<Long, Map<Integer, int[]>> toLight = new ConcurrentHashMap<>();
    private final Map<Long, Map<Integer, int[]>> madeLight = new ConcurrentHashMap<>();
    /** Per column, per section y: the blocks with a tile entity (BlockEntities26.key), until assembled. */
    private final Map<Long, Map<Integer, int[]>> tiles = new ConcurrentHashMap<>();
    /** Per column: what generation wrote into its block entities (a chest's loot, a spawner's mob), until assembled. */
    private final Map<Long, Map<Integer, BlockEntities26.Gen>> blockEntities = new ConcurrentHashMap<>();
    /** Per column: the mobs generation placed (Entities26), until the chunk is in the world. */
    private final Map<Long, java.util.List<com.futureold.worldgen.nbt.CompoundTag>> madeEntities = new ConcurrentHashMap<>();
    /** Per chunk assembled: the mobs to put into the world (1.7.10's tags), until it is in the world. */
    private final Map<Long, java.util.List<net.minecraft.nbt.NBTTagCompound>> entities = new ConcurrentHashMap<>();
    /**
     * The chunks made whose natural mobs of generation (NaturalSpawner.spawnMobsForChunkGeneration: 26.3's status
     * SPAWN) are not spawned yet: spawned once the chunks next to them are in the world (Wake, entity/spawn).
     */
    private final java.util.Set<Long> toSpawn = ConcurrentHashMap.newKeySet();

    /** Per column: 26.4's biomes by quarts (Biomes3D), until assembled. */
    private final Map<Long, byte[]> madeBiomes = new ConcurrentHashMap<>();
    /** The chunks made in other threads ahead of being asked for; null where ExtendedHeight does it. */
    private final ChunkWorkers workers;

    /**
     * The generator of a dimension of 26.4 (low: the overworld in 0…255, {@link LowWorld}). The Nether's and the End's
     * heights are 1.7.10's, 0…255 as 26.4's.
     */
    public ChunkProvider26(World world, Terrain26.Dimension dimension, boolean low) {
        this.world = world;
        this.shift = com.futureold.compat.Height.shift(world);
        this.terrain = new Terrain26(world.getSeed(), dimension, low);
        this.decorations = new Decorations26(terrain);
        this.workers = lightsItself() ? new ChunkWorkers(world, this) : null;
        this.mapGens = ModdedMapGens.of(world, this, dimension);
    }

    /** The terrain step of 1.7.10 for other mods ({@link ModdedMapGens}); null on a client. */
    private final ModdedMapGens mapGens;

    /**
     * The generator of the Nether or the End of a world of 26.4 (mixins/early/MixinWorldProviderGenerator26), or null in
     * another world (its own 1.7.10's).
     */
    public static IChunkProvider forDimension(World world) {
        if (!WorldTypes26.is26(world)) {
            return null;
        }
        Terrain26.Dimension dimension = world.provider instanceof net.minecraft.world.WorldProviderHell ? Terrain26.Dimension.NETHER
            : world.provider instanceof net.minecraft.world.WorldProviderEnd ? Terrain26.Dimension.END : null;
        if (dimension == null) {
            return null;
        }
        return WorldTypes26.isLow(world) ? new ChunkProvider26(world, dimension, false) : WorldType26.generator(world, dimension);
    }

    /**
     * The generator of 26.4 of a server's world, or null. Chunks are asked for through the world's own provider, which
     * holds it.
     */
    public static ChunkProvider26 of(World world) {
        return world != null && !world.isRemote && world instanceof net.minecraft.world.WorldServer server
            && server.theChunkProviderServer != null
            && server.theChunkProviderServer.currentChunkProvider instanceof ChunkProvider26 p ? p : null;
    }

    /** The chunks are made and lit here ({@link ChunkWorkers}, {@link FirstLight}), not by ExtendedHeight. */
    boolean lightsItself() {
        return true;
    }

    /** The world's chunks after FEATURES (its spawn is found in them, Spawn26). */
    Decorations26 decorations() {
        return decorations;
    }

    private static long key(int cx, int cz) {
        return (long) cx << 32 | cz & 0xFFFFFFFFL;
    }

    // ---- making a column (any thread) ----

    /** A block of a section written (local coordinates). */
    interface SectionOut {

        void set(int x, int y, int z, net.minecraft.block.Block block, int meta);
    }

    static boolean onServerThread() {
        return "Server thread".equals(Thread.currentThread().getName());
    }

    /** The column's chunk of 26.4 made: what of it is not blocks is kept; its sections come next ({@link #section}). */
    ChunkAccess column(int cx, int cz) {
        long k = key(cx, cz);
        long t0 = System.nanoTime();
        ChunkAccess chunk = decorations.finished(cx, cz);
        if (onServerThread()) {
            timed(System.nanoTime() - t0);
        }
        Map<Integer, BlockEntities26.Gen> gens = BlockEntities26.of(chunk);
        if (gens != null) {
            blockEntities.put(k, gens);
        }
        java.util.List<com.futureold.worldgen.nbt.CompoundTag> mobs = Entities26.of(chunk);
        if (mobs != null) {
            madeEntities.put(k, mobs);
        }
        if (chunk.getHighestFilledSectionIndex() >= 0) {
            columns.put(k, chunk);
        }
        // 26.3's biomes by quarts (Biomes3D: the mod's); the column's in the chunk's array is its vanilla pair, the same
        // function as the world's chunk manager (WorldChunkManager26, docs/world-compat.md)
        madeBiomes.put(k, terrain.dimension() == Terrain26.Dimension.OVERWORLD
            ? Biomes3D.quarts(cx, cz, chunk::getNoiseBiome)
            // the Nether's and the End's biomes are the same at every height (their sources read no depth)
            : Biomes3D.flat(cx, cz, terrain));
        // for the columns' vanilla biomes, which the server thread may ask for: kept by the terrain
        terrain.land(cx, cz);
        return chunk;
    }

    /** The vanilla biome of a column in the chunk's array (WorldChunkManager26's). */
    net.minecraft.world.biome.BiomeGenBase vanillaColumn(int x, int z) {
        return terrain.vanillaBiome(x >> 2, z >> 2);
    }

    /** The blocks of section sy (26.3's) of a column made ({@link #column}). */
    void section(int cx, int cz, int sy, SectionOut w) {
        long key = key(cx, cz);
        ChunkAccess chunk = columns.get(key);
        if (chunk == null) {
            chunk = decorations.finished(cx, cz);
        }
        int index = chunk.getSectionIndexFromSectionY(sy);
        if (index == chunk.getHighestFilledSectionIndex()) {
            columns.remove(key);
        }
        if (index < 0 || index >= chunk.getSectionsCount()) {
            return;
        }
        BlockState[] section = chunk.section(index);
        if (section == null) {
            return;
        }
        java.util.BitSet postProcess = postProcessing(chunk, cx, cz, sy);
        int[] wake = null;
        int wakes = 0;
        int[] water = null;
        int waters = 0;
        int[] tile = null;
        int tileCount = 0;
        int[] light = null;
        int lights = 0;
        for (int i = 0; i < 4096; i++) {
            BlockState s = section[i];
            if (s != null && !s.isAir()) {
                LegacyStates.Legacy l = LegacyStates.of(s);
                if (postProcess != null && postProcess.get(i) && (l.block == net.minecraft.init.Blocks.water || l.block == net.minecraft.init.Blocks.lava)) {
                    // LevelChunk.postProcessGeneration: the fluid ticks on load (Wake), still until then
                    w.set(i & 15, i >> 8, i >> 4 & 15, l.block, l.meta);
                    if (wake == null) {
                        wake = new int[64];
                    } else if (wakes == wake.length) {
                        wake = java.util.Arrays.copyOf(wake, wakes * 2);
                    }
                    wake[wakes++] = i;
                    continue;
                }
                if (l != WATER && !s.getFluidState().isEmpty() && s.getFluidState().is(FluidTags.WATER)) {
                    if (l == LegacyStates.AIR) {
                        l = WATER;
                    } else if (Waterlog.canHold(l.block, l.meta)) {
                        if (water == null) {
                            water = new int[64];
                        } else if (waters == water.length) {
                            water = java.util.Arrays.copyOf(water, waters * 2);
                        }
                        water[waters++] = i;
                    }
                }
                if (l != LegacyStates.AIR) {
                    w.set(i & 15, i >> 8, i >> 4 & 15, l.block, l.meta);
                    if (s.getLightEmission() > 0 && l.block.getLightValue() == 0) {
                        if (light == null) {
                            light = new int[16];
                        } else if (lights == light.length) {
                            light = java.util.Arrays.copyOf(light, lights * 2);
                        }
                        light[lights++] = i;
                    }
                    if (l.block.hasTileEntity(l.meta)) {
                        if (tile == null) {
                            tile = new int[16];
                        } else if (tileCount == tile.length) {
                            tile = java.util.Arrays.copyOf(tile, tileCount * 2);
                        }
                        tile[tileCount++] = BlockEntities26.key(i & 15, sy << 4 | i >> 8, i >> 4 & 15);
                    }
                }
            }
        }
        // the world's section y from here on (the tile entities' keys stay 26.3's, as the generation's data: place)
        int worldSy = sy + (shift >> 4);
        if (water != null) {
            waterlogged.computeIfAbsent(key, k -> new ConcurrentHashMap<>()).put(worldSy, java.util.Arrays.copyOf(water, waters));
        }
        if (tile != null) {
            tiles.computeIfAbsent(key, k -> new ConcurrentHashMap<>()).put(sy, java.util.Arrays.copyOf(tile, tileCount));
        }
        if (wake != null) {
            madeWake.computeIfAbsent(key, k -> new ConcurrentHashMap<>()).put(worldSy, java.util.Arrays.copyOf(wake, wakes));
        }
        if (light != null) {
            madeLight.computeIfAbsent(key, k -> new ConcurrentHashMap<>()).put(worldSy, java.util.Arrays.copyOf(light, lights));
        }
    }

    /** The chunk's positions marked for post processing in section sy (index y << 8 | z << 4 | x), or null. */
    private static java.util.BitSet postProcessing(ChunkAccess chunk, int cx, int cz, int sy) {
        java.util.BitSet out = null;
        for (com.futureold.worldgen.core.BlockPos p : chunk.postProcessing()) {
            if (p.getY() >> 4 == sy && p.getX() >> 4 == cx && p.getZ() >> 4 == cz) {
                if (out == null) {
                    out = new java.util.BitSet(4096);
                }
                out.set((p.getY() & 15) << 8 | (p.getZ() & 15) << 4 | p.getX() & 15);
            }
        }
        return out;
    }

    /**
     * The post processing's fluid ticks of a chunk of a world "Default (26.3)", once it and the chunks next to it are
     * in the world (26.3 ticks a chunk's fluids when it is full, with its neighbours loaded): a 1.7.10 fluid flowing
     * into a chunk not loaded makes it, whose own fluids then woke at once would make the next (a flight over new
     * chunks made a chain of them). The ticks of a chunk waiting are kept until they are scheduled. The mobs generation
     * placed in the chunk go into the world then too ({@link Entities26}), and its containers' exploration maps are
     * made ({@link BlockEntities26#explore}).
     */
    public static final class Wake {

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onLoad(net.minecraftforge.event.world.ChunkEvent.Load event) {
            World world = event.world;
            ChunkProvider26 provider = of(world);
            if (provider == null) {
                return;
            }
            Chunk chunk = event.getChunk();
            // the containers' exploration maps (their stacks' tag until then)
            BlockEntities26.explore((net.minecraft.world.WorldServer) world, chunk);
            if (!provider.entities.isEmpty()) {
                // taken before they are made: a mob that fails is not made again, nor saved to be
                java.util.List<net.minecraft.nbt.NBTTagCompound> mobs = provider.entities.remove(key(chunk.xPosition, chunk.zPosition));
                if (mobs != null) {
                    Entities26.spawn(world, chunk, mobs);
                }
            }
            if (!provider.toLight.isEmpty() && !provider.lightsItself()) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        tryLight(provider, (net.minecraft.world.WorldServer) world, chunk.xPosition + dx, chunk.zPosition + dz);
                    }
                }
            }
            if (!provider.toSpawn.isEmpty()) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        trySpawn(provider, (net.minecraft.world.WorldServer) world, chunk.xPosition + dx, chunk.zPosition + dz);
                    }
                }
            }
            if (provider.toWake.isEmpty()) {
                return;
            }
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    tryWake(provider, (net.minecraft.world.WorldServer) world, chunk.xPosition + dx, chunk.zPosition + dz);
                }
            }
        }

        /**
         * The blocks of a chunk whose light is by their meta ({@link #toLight}), lit once the chunks next to it are in
         * the world: their light (15 blocks at most) stays in them. A chunk goes to the clients after its first light,
         * which waits for the chunks within 2 (MixinWorld): so every chunk this light reaches gets it before it is sent.
         * Lit before by World.func_147451_t once the chunks within 2 of this one were in the world (its light needs the
         * chunks 17 blocks around), a chunk next to it whose own were in the world first had gone to the clients without
         * it; a client never relights such a block (Chunk.enqueueRelightChecks looks at the light without meta), and
         * the block change sent after it does not relight (the block is the same): dark patches at chunk edges, a hopper
         * dark by a lit bulb.
         */
        /** The chunk's natural mobs of generation, once the chunks next to it are in the world (their blocks read, none made). */
        private static void trySpawn(ChunkProvider26 provider, net.minecraft.world.WorldServer world, int cx, int cz) {
            long k = key(cx, cz);
            if (!provider.toSpawn.contains(k)) {
                return;
            }
            net.minecraft.world.gen.ChunkProviderServer loaded = world.theChunkProviderServer;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (!loaded.chunkExists(cx + dx, cz + dz)) {
                        return;
                    }
                }
            }
            provider.toSpawn.remove(k);
            com.futureold.entity.spawn.NaturalSpawner26.spawnsForChunkGeneration(world, cx, cz);
        }

        private static void tryLight(ChunkProvider26 provider, net.minecraft.world.WorldServer world, int cx, int cz) {
            long k = key(cx, cz);
            if (!provider.toLight.containsKey(k)) {
                return;
            }
            net.minecraft.world.gen.ChunkProviderServer loaded = world.theChunkProviderServer;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (!loaded.chunkExists(cx + dx, cz + dz)) {
                        return;
                    }
                }
            }
            Map<Integer, int[]> sections = provider.toLight.remove(k);
            if (sections == null) {
                return;
            }
            LightSpread light = new LightSpread(world, net.minecraft.world.EnumSkyBlock.Block);
            int x0 = cx << 4, z0 = cz << 4;
            for (Map.Entry<Integer, int[]> e : sections.entrySet()) {
                int y0 = e.getKey() << 4;
                for (int i : e.getValue()) {
                    light.seed(x0 + (i & 15), y0 + (i >> 8), z0 + (i >> 4 & 15));
                }
            }
            light.spread();
        }

        /**
         * What is left to do of a chunk saved (as it unloads, or with the world): the fluids to tick and the blocks to
         * light (section y << 12 | local y << 8 | z << 4 | x), the mobs to put in (their tags).
         */
        private static final String TO_WAKE = "futureold:ToWake", TO_LIGHT = "futureold:ToLight", ENTITIES = "futureold:Entities26",
            TO_SPAWN = "futureold:ToSpawn";

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onDataSave(net.minecraftforge.event.world.ChunkDataEvent.Save event) {
            ChunkProvider26 provider = of(event.world);
            if (provider == null) {
                return;
            }
            Chunk chunk = event.getChunk();
            long k = key(chunk.xPosition, chunk.zPosition);
            net.minecraft.nbt.NBTTagCompound level = event.getData().getCompoundTag("Level");
            // 1.7.10 unloads a chunk, then saves it: then it is the saved data's only
            boolean unloaded = !chunk.isChunkLoaded;
            save(level, TO_WAKE, unloaded ? provider.toWake.remove(k) : provider.toWake.get(k));
            save(level, TO_LIGHT, unloaded ? provider.toLight.remove(k) : provider.toLight.get(k));
            if (unloaded ? provider.toSpawn.remove(k) : provider.toSpawn.contains(k)) {
                level.setBoolean(TO_SPAWN, true);
            }
            java.util.List<net.minecraft.nbt.NBTTagCompound> mobs = unloaded ? provider.entities.remove(k) : provider.entities.get(k);
            if (mobs != null) {
                net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
                for (net.minecraft.nbt.NBTTagCompound mob : mobs) {
                    list.appendTag(mob.copy());
                }
                level.setTag(ENTITIES, list);
            }
        }

        private static void save(net.minecraft.nbt.NBTTagCompound level, String name, Map<Integer, int[]> sections) {
            if (sections == null) {
                return;
            }
            int n = 0;
            for (int[] positions : sections.values()) {
                n += positions.length;
            }
            int[] out = new int[n];
            n = 0;
            for (Map.Entry<Integer, int[]> e : sections.entrySet()) {
                for (int i : e.getValue()) {
                    out[n++] = e.getKey() << 12 | i;
                }
            }
            level.setIntArray(name, out);
        }

        /** Before ChunkEvent.Load (onLoad does what of it can be done then). */
        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onDataLoad(net.minecraftforge.event.world.ChunkDataEvent.Load event) {
            ChunkProvider26 provider = of(event.world);
            if (provider == null) {
                return;
            }
            Chunk chunk = event.getChunk();
            long k = key(chunk.xPosition, chunk.zPosition);
            // a column the worker threads made again for this saved chunk (aheadOf) is not its
            provider.forget(chunk.xPosition, chunk.zPosition);
            net.minecraft.nbt.NBTTagCompound level = event.getData().getCompoundTag("Level");
            load(level, TO_WAKE, provider.toWake, k);
            load(level, TO_LIGHT, provider.toLight, k);
            if (level.getBoolean(TO_SPAWN)) {
                provider.toSpawn.add(k);
            }
            if (level.hasKey(ENTITIES, 9)) {
                net.minecraft.nbt.NBTTagList list = level.getTagList(ENTITIES, 10);
                java.util.List<net.minecraft.nbt.NBTTagCompound> mobs = new java.util.ArrayList<>(list.tagCount());
                for (int i = 0; i < list.tagCount(); i++) {
                    mobs.add(list.getCompoundTagAt(i));
                }
                if (!mobs.isEmpty()) {
                    provider.entities.put(k, mobs);
                }
            }
        }

        private static void load(net.minecraft.nbt.NBTTagCompound level, String name, Map<Long, Map<Integer, int[]>> to, long k) {
            if (!level.hasKey(name, 11)) {
                return;
            }
            int[] all = level.getIntArray(name);
            Map<Integer, Integer> counts = new java.util.HashMap<>();
            for (int p : all) {
                counts.merge(p >> 12, 1, Integer::sum);
            }
            Map<Integer, int[]> sections = new ConcurrentHashMap<>();
            Map<Integer, Integer> filled = new java.util.HashMap<>();
            for (int p : all) {
                int sy = p >> 12;
                int[] positions = sections.computeIfAbsent(sy, y -> new int[counts.get(y)]);
                int at = filled.merge(sy, 1, Integer::sum) - 1;
                positions[at] = p & 0xFFF;
            }
            if (!sections.isEmpty()) {
                to.put(k, sections);
            }
        }

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onUnload(net.minecraftforge.event.world.ChunkEvent.Unload event) {
            ChunkProvider26 provider = of(event.world);
            if (provider != null) {
                provider.firstLight.forget(event.getChunk());
            }
        }

        @cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void onWorldUnload(net.minecraftforge.event.world.WorldEvent.Unload event) {
            ChunkProvider26 provider = of(event.world);
            if (provider == null) {
                return;
            }
            if (provider.workers != null) {
                provider.workers.close();
            }
            // saved already (1.7.10 saves a world before its Unload); other mods that keep the world in their
            // statics (HBM's RTTYSystem, Hodgepodge's closed containers) would keep these gigabytes with it
            provider.decorations.clear();
            provider.terrain.clearCaches();
            for (Map<Long, ?> m : java.util.List.<Map<Long, ?>>of(provider.columns, provider.waterlogged,
                provider.toWake, provider.madeWake, provider.toLight, provider.madeLight, provider.tiles,
                provider.blockEntities, provider.madeEntities, provider.entities, provider.madeBiomes)) {
                m.clear();
            }
            provider.toSpawn.clear();
        }

        private static void tryWake(ChunkProvider26 provider, net.minecraft.world.WorldServer world, int cx, int cz) {
            long k = key(cx, cz);
            if (!provider.toWake.containsKey(k)) {
                return;
            }
            net.minecraft.world.gen.ChunkProviderServer loaded = world.theChunkProviderServer;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (!loaded.chunkExists(cx + dx, cz + dz)) {
                        return;
                    }
                }
            }
            Map<Integer, int[]> sections = provider.toWake.remove(k);
            if (sections == null) {
                return;
            }
            int x0 = cx << 4, z0 = cz << 4;
            for (Map.Entry<Integer, int[]> e : sections.entrySet()) {
                int y0 = e.getKey() << 4;
                for (int i : e.getValue()) {
                    LiveLevel26.wake(world, x0 + (i & 15), y0 + (i >> 8), z0 + (i >> 4 & 15));
                }
            }
        }
    }

    /**
     * The terrain step of other mods ({@link ModdedMapGens}), the tile entities of the blocks that have one ({@link BlockEntities26}) and the water of the 26.3 blocks that
     * hold it (server thread, the chunk not in the world yet); the column's chunk is done for the decorations
     * ({@link Decorations26#placed}).
     */
    void assembled(Chunk chunk) {
        if (mapGens != null && mapGens.apply(chunk)) {
            // what the mods changed (an oil spill's pit) in the height map and the first sky light
            chunk.generateSkylightMap();
        }
        decorations.placed(chunk.xPosition, chunk.zPosition);
        long k = key(chunk.xPosition, chunk.zPosition);
        byte[] quarts = madeBiomes.remove(k);
        if (quarts != null) {
            Biomes3D.generated(world, chunk.xPosition, chunk.zPosition, quarts);
        }
        // what is left to do when it is in the world becomes the chunk's now (Wake)
        Map<Integer, int[]> wake = madeWake.remove(k);
        if (wake != null) {
            toWake.put(k, wake);
        }
        Map<Integer, int[]> light = madeLight.remove(k);
        if (light != null) {
            toLight.put(k, light);
        }
        java.util.List<com.futureold.worldgen.nbt.CompoundTag> mobs = madeEntities.remove(k);
        if (mobs != null) {
            entities.put(k, Entities26.toNbt(mobs, shift));
        }
        toSpawn.add(k);
        Map<Integer, BlockEntities26.Gen> gens = blockEntities.remove(k);
        Map<Integer, int[]> withTiles = tiles.remove(k);
        if (withTiles != null) {
            for (int[] positions : withTiles.values()) {
                BlockEntities26.place(world, chunk, positions, gens, shift);
            }
        }
        Map<Integer, int[]> sections = waterlogged.remove(k);
        if (sections == null) {
            return;
        }
        for (Map.Entry<Integer, int[]> e : sections.entrySet()) {
            int baseY = e.getKey() << 4;
            for (int i : e.getValue()) {
                Waterlog.setWaterlogged(chunk, i & 15, baseY + (i >> 8), i >> 4 & 15);
            }
        }
    }

    // ---- IChunkProvider (main thread) ----

    /** What a column made leaves until it is assembled, dropped: a chunk saved is loaded in its place, or no one asked for it. */
    void forget(int cx, int cz) {
        long k = key(cx, cz);
        columns.remove(k);
        madeWake.remove(k);
        madeLight.remove(k);
        madeEntities.remove(k);
        madeBiomes.remove(k);
        blockEntities.remove(k);
        tiles.remove(k);
        waterlogged.remove(k);
    }

    /** A column's sections (any thread), 0…15. */
    net.minecraft.world.chunk.storage.ExtendedBlockStorage[] make(int cx, int cz, boolean sky) {
        ChunkAccess chunk = column(cx, cz);
        net.minecraft.world.chunk.storage.ExtendedBlockStorage[] out = new net.minecraft.world.chunk.storage.ExtendedBlockStorage[16];
        int top = chunk.getHighestFilledSectionIndex();
        // every section up to the top one: 1.7.10 makes a missing one anew when its light is set, and the column's with it
        for (int sy = 0; top >= 0 && sy <= Math.min(15, chunk.getSectionYFromSectionIndex(top)); sy++) {
            net.minecraft.world.chunk.storage.ExtendedBlockStorage section = new net.minecraft.world.chunk.storage.ExtendedBlockStorage(sy << 4, sky);
            section(cx, cz, sy, (x, y, z, block, meta) -> {
                section.func_150818_a(x, y, z, block);
                if (meta != 0) {
                    section.setExtBlockMetadata(x, y, z, meta);
                }
            });
            out[sy] = section;
        }
        return out;
    }

    @Override
    public Chunk provideChunk(int cx, int cz) {
        Chunk chunk = new Chunk(world, cx, cz);
        chunk.setStorageArrays(workers.take(cx, cz));
        // the array's biomes as any reader gets them of a chunk without them: the chunk manager's (WorldChunkManager26,
        // the Nether's and the End's own), and no id written by hand (mods widen the array)
        net.minecraft.world.biome.WorldChunkManager biomes = world.getWorldChunkManager();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                chunk.getBiomeGenForWorldCoords(x, z, biomes);
            }
        }
        chunk.generateSkylightMap();
        assembled(chunk);
        return chunk;
    }

    ChunkWorkers workers() {
        return workers;
    }

    /**
     * A new chunk a player waits for (ChunkProviderServer.loadChunk with a callback, mixins/early/
     * MixinChunkProviderServerAsync26): true when it comes later, made in the worker threads.
     */
    public static boolean defer(World world, int cx, int cz, Runnable callback) {
        ChunkProvider26 provider = of(world);
        return provider != null && provider.workers != null && provider.workers.defer(cx, cz, callback);
    }

    /** The player no longer waits for it (mixins/early/MixinChunkIOExecutor26). */
    public static void drop(World world, int cx, int cz, Runnable callback) {
        ChunkProvider26 provider = of(world);
        if (provider != null && provider.workers != null) {
            provider.workers.drop(cx, cz, callback);
        }
    }

    /** The first light of a chunk made here (mixins/early/MixinChunkFirstLight26); false: 1.7.10's. */
    public static boolean firstLight(World world, Chunk chunk) {
        ChunkProvider26 provider = of(world);
        return provider != null && provider.lightsItself() && provider.firstLight.light(chunk);
    }

    private final FirstLight firstLight = new FirstLight(this);

    /** The blocks of a chunk whose light is by their meta, taken to be lit (section y → x | z << 4 | y << 8), or null. */
    Map<Integer, int[]> takeLights(int cx, int cz) {
        return toLight.remove(key(cx, cz));
    }

    // ---- timing in the log: the server thread's time in this generator against the time gone by ----

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger("futureold-worldgen");
    private long provided, provideNanos, firstNanos;

    private synchronized void timed(long nanos) {
        long now = System.nanoTime();
        if (provided == 0) {
            firstNanos = now - nanos;
        }
        provided++;
        provideNanos += nanos;
        if (provided % 500 == 0) {
            LOG.info("26.3 terrain: {} chunks made on the server thread (not ready from the workers), {} ms of {} ms since the first ({} ms a chunk)",
                provided, provideNanos / 1000000, (now - firstNanos) / 1000000, String.format("%.1f", provideNanos / 1e6 / provided));
            StringBuilder caller = new StringBuilder();
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            for (int i = 3; i < Math.min(st.length, 22); i++) {
                caller.append(System.lineSeparator()).append("    at ").append(st[i]);
            }
            LOG.info("26.3 terrain: the last one was asked for by{}", caller);
        }
    }

    @Override
    public Chunk loadChunk(int cx, int cz) {
        return provideChunk(cx, cz);
    }

    @Override
    public boolean chunkExists(int cx, int cz) {
        return true;
    }

    /** The features of 26.3 are the decoration stage's. */
    @Override
    public void populate(IChunkProvider provider, int cx, int cz) {
        // 26.3's chunk is whole already (decorated in generateColumn): vanilla's populate as other mods see it, its
        // events without its content, as ChunkProviderGenerate, ChunkProviderHell and ChunkProviderEnd post them
        // (docs/world-compat.md); GameRegistry.generateWorld follows (ChunkProviderServer.populate)
        java.util.Random rand = new java.util.Random(world.getSeed());
        long a = rand.nextLong() / 2L * 2L + 1L;
        long b = rand.nextLong() / 2L * 2L + 1L;
        rand.setSeed((long) cx * a + (long) cz * b ^ world.getSeed());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS
            .post(new net.minecraftforge.event.terraingen.PopulateChunkEvent.Pre(provider, world, rand, cx, cz, false));
        boolean village = false;
        int x = cx << 4, z = cz << 4;
        if (terrain.dimension() != Terrain26.Dimension.END) {
            if (terrain.dimension() == Terrain26.Dimension.OVERWORLD) {
                village = villageIn(cx, cz);
            }
            net.minecraftforge.common.MinecraftForge.EVENT_BUS
                .post(new net.minecraftforge.event.terraingen.DecorateBiomeEvent.Pre(world, rand, x, z));
            if (terrain.dimension() == Terrain26.Dimension.OVERWORLD) {
                net.minecraftforge.common.MinecraftForge.ORE_GEN_BUS
                    .post(new net.minecraftforge.event.terraingen.OreGenEvent.Pre(world, rand, x, z));
                net.minecraftforge.common.MinecraftForge.ORE_GEN_BUS
                    .post(new net.minecraftforge.event.terraingen.OreGenEvent.Post(world, rand, x, z));
            }
            net.minecraftforge.common.MinecraftForge.EVENT_BUS
                .post(new net.minecraftforge.event.terraingen.DecorateBiomeEvent.Post(world, rand, x, z));
        }
        net.minecraftforge.common.MinecraftForge.EVENT_BUS
            .post(new net.minecraftforge.event.terraingen.PopulateChunkEvent.Post(provider, world, rand, cx, cz, village));
    }

    /** MapGenVillage.generateStructuresInChunk's answer: a village of 26.3 reaches the chunk. */
    private boolean villageIn(int cx, int cz) {
        if (!world.getWorldInfo().isMapFeaturesEnabled()) {
            return false;
        }
        Structures26 structures = terrain.structures();
        for (com.futureold.worldgen.world.level.levelgen.structure.StructureStart start : structures.startsReaching(cx, cz)) {
            String name = structures.name(start.getStructure());
            if (name != null && name.startsWith("minecraft:village_")) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean saveChunks(boolean all, IProgressUpdate progress) {
        return true;
    }

    @Override
    public boolean unloadQueuedChunks() {
        return false;
    }

    @Override
    public boolean canSave() {
        return true;
    }

    @Override
    public String makeString() {
        return terrain.dimension() == Terrain26.Dimension.OVERWORLD ? "Default (26.3)"
            : terrain.dimension() == Terrain26.Dimension.NETHER ? "Nether (26.3)" : "End (26.3)";
    }

    /**
     * The biome's mobs at the point, or a structure's own (26.3's ChunkGenerator.getMobsAt: a spawn override of the
     * structure whose piece or box holds the point; a trial chamber's are none).
     */
    @Override
    @SuppressWarnings("rawtypes")
    public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
        List<net.minecraft.world.biome.BiomeGenBase.SpawnListEntry> override = spawnOverride(type, x, y, z);
        return override != null ? override : com.futureold.compat.Height.biome(world, x, y, z).getSpawnableList(type);
    }

    /**
     * ChunkGenerator.getMobsAt's structure (entity/spawn/NaturalSpawner26): the spawn override of the category at the
     * point (26.3's), or null.
     */
    public com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride spawnOverride26(
        com.futureold.worldgen.world.entity.MobCategory category, int x, int y, int z) {
        return terrain.structures().spawnOverrideAt(category, x, y - shift, z);
    }

    /** StructureManager.getStructureAt(pos, structure).isValid(): a start of the structure (its id) whose box holds the point. */
    public boolean inStructure(String structure, int x, int y, int z) {
        y -= shift;
        Structures26 structures = terrain.structures();
        for (com.futureold.worldgen.world.level.levelgen.structure.StructureStart start : structures.startsReaching(x >> 4, z >> 4)) {
            if (structure.equals(structures.name(start.getStructure())) && start.getBoundingBox().isInside(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** A structure's mobs of the type at the point (a new list), or null where no structure overrides them. */
    List<net.minecraft.world.biome.BiomeGenBase.SpawnListEntry> spawnOverride(EnumCreatureType type, int x, int y, int z) {
        // not a switch: Forge's EnumHelper may add types the switch's table has not
        com.futureold.worldgen.world.entity.MobCategory category = type == EnumCreatureType.monster
            ? com.futureold.worldgen.world.entity.MobCategory.MONSTER
            : type == EnumCreatureType.creature ? com.futureold.worldgen.world.entity.MobCategory.CREATURE
                : type == EnumCreatureType.ambient ? com.futureold.worldgen.world.entity.MobCategory.AMBIENT
                    : type == EnumCreatureType.waterCreature ? com.futureold.worldgen.world.entity.MobCategory.WATER_CREATURE : null;
        if (category == null) {
            return null;
        }
        com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride override = terrain.structures()
            .spawnOverrideAt(category, x, y - shift, z);
        if (override == null) {
            return null;
        }
        return new java.util.ArrayList<>(SPAWN_ENTRIES.computeIfAbsent(override, ChunkProvider26::spawnEntries));
    }

    /**
     * A structure's spawn override as 1.7.10's entries, made once: WorldServer.canCreatureTypeSpawnHere asks the list
     * again and finds the picked entry in it by identity (a new entry each time and nothing spawns).
     */
    private static final Map<com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride, List<net.minecraft.world.biome.BiomeGenBase.SpawnListEntry>> SPAWN_ENTRIES = new java.util.concurrent.ConcurrentHashMap<>();

    private static List<net.minecraft.world.biome.BiomeGenBase.SpawnListEntry> spawnEntries(
        com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride override) {
        List<net.minecraft.world.biome.BiomeGenBase.SpawnListEntry> out = new java.util.ArrayList<>();
        for (com.futureold.worldgen.util.random.Weighted<com.futureold.worldgen.world.level.biome.MobSpawnSettings.SpawnerData> w : override
            .spawns()
            .unwrap()) {
            Class<? extends net.minecraft.entity.EntityLiving> mob = structureMob(w.value().type().id());
            if (mob != null) {
                out.add(new net.minecraft.world.biome.BiomeGenBase.SpawnListEntry(mob, w.weight(), w.value().count().minInclusive(),
                    w.value().count().maxInclusive()));
            }
        }
        return java.util.Collections.unmodifiableList(out);
    }

    /**
     * The mob of a structure's spawns (26.3's id): 1.7.10's, else the mod's by its spawn egg (an outpost's pillager:
     * its own spawn rules and finalizeSpawn, a patrol leader at times, as 26.3's natural spawn). (1.7.10's lists of
     * getPossibleCreatures; 26.3's natural spawning reads 26.3's: entity/spawn/NaturalSpawner26.)
     */
    @SuppressWarnings("unchecked")
    private static Class<? extends net.minecraft.entity.EntityLiving> structureMob(String id) {
        Class<? extends net.minecraft.entity.EntityLiving> mob = LegacyBiome.vanillaMob(id);
        if (mob != null) {
            return mob;
        }
        com.futureold.item.ItemModSpawnEgg egg = com.futureold.item.ItemModSpawnEgg.ofMob(id.substring(id.indexOf(':') + 1));
        // the mod's own mobs (an egg of 1.7.10's mob of another kind, a wither skeleton, is not its class)
        Object c = egg == null || !egg.entityName().startsWith(com.futureold.FutureOld.MOD_ID + ".") ? null
            : net.minecraft.entity.EntityList.stringToClassMapping.get(egg.entityName());
        return c instanceof Class<?> k && net.minecraft.entity.EntityLiving.class.isAssignableFrom(k)
            ? (Class<? extends net.minecraft.entity.EntityLiving>) k
            : null;
    }

    /** The eye of ender's stronghold (World.findClosestStructure "Stronghold"): 26.3's, Locate26.eyeOfEnder. */
    @Override
    public ChunkPosition func_147416_a(World world, String name, int x, int y, int z) {
        if (!"Stronghold".equals(name) || !world.getWorldInfo().isMapFeaturesEnabled()) {
            return null;
        }
        com.futureold.worldgen.core.BlockPos found = Locate26.eyeOfEnder(terrain, x, y - shift, z);
        return found == null ? null : new ChunkPosition(found.getX(), found.getY() + shift, found.getZ());
    }

    @Override
    public int getLoadedChunkCount() {
        return 0;
    }

    @Override
    public void recreateStructures(int cx, int cz) {}

    @Override
    public void saveExtraData() {}
}
