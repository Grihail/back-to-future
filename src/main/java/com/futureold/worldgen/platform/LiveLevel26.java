package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFlowerPot;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;
import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.core.registries.Registries;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.tags.FluidTags;
import com.futureold.worldgen.util.RandomSource;
import com.futureold.worldgen.world.level.ChunkPos;
import com.futureold.worldgen.world.level.WorldGenLevel;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.block.state.properties.BlockStateProperties;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;
import com.futureold.worldgen.world.level.levelgen.Heightmap;
import com.futureold.worldgen.world.level.material.Fluid;
import com.futureold.worldgen.world.level.material.FluidState;
import com.futureold.worldgen.world.ticks.LevelTickAccess;

/**
 * 26.3's ServerLevel to what /place puts into a loaded world (command/PlaceCommand, {@link Place26}): a feature, a
 * jigsaw, a structure, a template, written by 26.3's code into columns of 26.3 states read from the world's chunks
 * when first touched (a chunk not loaded is loaded, as ServerLevel.getChunk loads it; {@link LegacyStates#state}, a
 * block the table has not is stone or, if replaceable, air), then put into the world by {@link #commit}.
 * <p>
 * The commit, in the order the blocks were first written: each that differs from the world's goes in with setBlock
 * flag 2 (to the clients; the world makes its tile entity and relights it, also a block lit by its meta), water in a
 * block that holds it (waterlog/Waterlog). Then the neighbours of those written with flag 1 (26.3's UPDATE_NEIGHBORS)
 * or told by the code (a template's updateNeighborsAt) are told, all at once: the order of a column is not the
 * placement's, and a torch told before its wall is in would drop. The ticks asked for are scheduled; a still fluid that
 * can flow flows (26.3's LiquidBlock.onPlace ticks every fluid placed; 1.7.10's still water would wait for a
 * neighbour). The data generation wrote into block entities (a chest's loot, a spawner's mob, a template's data) goes
 * into the world's tile entities ({@link BlockEntities26#applyLive}), the mobs into the world ({@link Entities26}).
 * <p>
 * A cubic world of ExtendedHeight is read 256 blocks above and below the place (its columns have no bottom).
 * <p>
 * Its positions are 26.3's: a world kept above 26.3's y (Height.shift) is read and written that much higher.
 */
public final class LiveLevel26 implements WorldGenLevel {

    private static final int CUBIC_WINDOW = 256;
    private static final LegacyStates.Legacy WATER = LegacyStates.of(Blocks.WATER.defaultBlockState());

    private final World world;
    private final @Nullable Terrain26 terrain;
    /** The world's y less 26.3's (Height.shift). */
    private final int shift;
    private final int minY;
    private final int height;
    private final RandomSource random;
    private final Map<Long, ChunkAccess> chunks = new HashMap<>();
    /** The positions written, in the order first written, with their flags or-ed. */
    private final LinkedHashMap<BlockPos, Integer> written = new LinkedHashMap<>();
    private final Set<BlockPos> neighbors = new LinkedHashSet<>();
    private final Map<BlockPos, Integer> blockTicks = new LinkedHashMap<>();
    private final Set<BlockPos> fluidTicks = new LinkedHashSet<>();
    private final Map<String, Holder<Biome>> biomes = new HashMap<>();
    private final Level level;

    /** The world (server) at about height y (a cubic world's window), with its 26.3 generator if it has one. */
    public LiveLevel26(World world, @Nullable Terrain26 terrain, int y) {
        this.world = world;
        this.terrain = terrain;
        this.shift = Height.shift(world);
        if (Height.isCubic(world)) {
            this.minY = Math.floorDiv(y, 16) * 16 - CUBIC_WINDOW;
            this.height = 2 * CUBIC_WINDOW;
        } else {
            this.minY = Math.floorDiv(Height.minY(world), 16) * 16 - shift;
            this.height = (Math.floorDiv(Height.maxY(world), 16) * 16 + 16) - this.minY;
        }
        this.random = RandomSource.create(world.rand.nextLong());
        ChunkSource source = () -> terrain;
        long seed = world.getSeed();
        this.level = new Level() {

            @Override
            public ChunkSource getChunkSource() {
                return source;
            }

            @Override
            public long getSeed() {
                return seed;
            }
        };
    }

    public World world() {
        return world;
    }

    /** The world's y less 26.3's: the level's positions are 26.3's. */
    public int shift() {
        return shift;
    }

    // ---- chunks: the world's, read when first touched ----

    @Override
    public ChunkAccess getChunk(int chunkX, int chunkZ) {
        long key = ChunkPos.pack(chunkX, chunkZ);
        ChunkAccess chunk = chunks.get(key);
        if (chunk == null) {
            chunk = read(chunkX, chunkZ);
            chunks.put(key, chunk);
        }
        return chunk;
    }

    /** ServerLevel.hasChunk: read already, or loaded. */
    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return chunks.containsKey(ChunkPos.pack(chunkX, chunkZ)) || world.getChunkProvider().chunkExists(chunkX, chunkZ);
    }

    /** The world's chunk (loaded if it is not) as 26.3 states, its final heightmaps made from them when asked. */
    private ChunkAccess read(int chunkX, int chunkZ) {
        Chunk chunk = world.getChunkFromChunkCoords(chunkX, chunkZ);
        ChunkAccess out = new ChunkAccess(new ChunkPos(chunkX, chunkZ), minY, height);
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        if (Height.isCubic(world)) {
            // the storage array of a cubic world is a window other mods see: the world's own blocks
            for (int y = minY; y < minY + height; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        net.minecraft.block.Block b = world.getBlock(x0 + x, y, z0 + z);
                        if (b != net.minecraft.init.Blocks.air) {
                            out.setBlockStateRaw(x, y, z, stateOf(b, world.getBlockMetadata(x0 + x, y, z0 + z), x0 + x, y, z0 + z));
                        }
                    }
                }
            }
        } else {
            for (ExtendedBlockStorage s : chunk.getBlockStorageArray()) {
                if (s == null || s.isEmpty()) {
                    continue;
                }
                int y0 = s.getYLocation() - shift;
                if (y0 < minY || y0 >= minY + height) {
                    continue;
                }
                for (int i = 0; i < 4096; i++) {
                    int x = i & 15, y = i >> 8, z = i >> 4 & 15;
                    net.minecraft.block.Block b = s.getBlockByExtId(x, y, z);
                    if (b != net.minecraft.init.Blocks.air) {
                        out.setBlockStateRaw(x, y0 + y, z,
                            stateOf(b, s.getExtBlockMetadata(x, y, z), x0 + x, y0 + y + shift, z0 + z));
                    }
                }
            }
        }
        out.terrainDone();
        return out;
    }

    /** The 26.3 state of a block of the world (the world's y): the table's, waterlogged if it holds water there. */
    private BlockState stateOf(net.minecraft.block.Block block, int meta, int x, int y, int z) {
        BlockState state = LegacyStates.state(block, meta);
        if (state == null) {
            net.minecraft.block.material.Material m = block.getMaterial();
            state = m == net.minecraft.block.material.Material.water ? Blocks.WATER.defaultBlockState()
                : m == net.minecraft.block.material.Material.lava ? Blocks.LAVA.defaultBlockState()
                : m.isReplaceable() ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState();
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && Waterlog.isWaterlogged(world, x, y, z)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED, true);
        }
        return state;
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public int getMinY() {
        return minY;
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        return getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)).getHeight(type, x & 15, z & 15) + 1;
    }

    /** The biome at a block: the 26.3 generator's (as its level's), else the 1.7.10 biome's of 26.3's name, or plains. */
    @Override
    public Holder<Biome> getBiome(BlockPos pos) {
        if (terrain != null) {
            return terrain.biomeAt(pos.getX(), pos.getY(), pos.getZ());
        }
        String name = com.futureold.advancement.Biomes26.name(Height.biome(world, pos.getX(), pos.getY() + shift, pos.getZ()));
        if (name == null || name.isEmpty() || DataPack.read("minecraft", "worldgen/biome/" + name + ".json") == null) {
            name = "plains";
        }
        return biomes.computeIfAbsent(name, n -> WorldgenRegistries.registry(Registries.BIOME).get(Identifier.withDefaultNamespace(n))
            .orElseThrow(() -> new IllegalStateException("No biome " + n)));
    }

    @Override
    public int getSeaLevel() {
        return terrain != null ? terrain.getSeaLevel() : 63;
    }

    @Override
    public long getSeed() {
        return world.getSeed();
    }

    /** 26.3's level random (/place's features, structures and jigsaws are placed with it). */
    @Override
    public RandomSource getRandom() {
        return random;
    }

    @Override
    public Level getLevel() {
        return level;
    }

    // ---- blocks ----

    @Override
    public BlockState getBlockState(BlockPos pos) {
        if (isOutsideBuildHeight(pos.getY())) {
            return Blocks.VOID_AIR.defaultBlockState();
        }
        return getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())).getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Override
    public boolean isStateAtPosition(BlockPos pos, Predicate<BlockState> predicate) {
        return predicate.test(getBlockState(pos));
    }

    @Override
    public boolean isFluidAtPosition(BlockPos pos, Predicate<FluidState> predicate) {
        return predicate.test(getFluidState(pos));
    }

    @Override
    public boolean ensureCanWrite(BlockPos pos) {
        return !isOutsideBuildHeight(pos.getY());
    }

    /** Level.setBlock: false outside the world and for the state already there (LevelChunk.setBlockState's null). */
    @Override
    public boolean setBlock(BlockPos pos, BlockState blockState, int updateFlags, int updateLimit) {
        if (isOutsideBuildHeight(pos.getY())) {
            return false;
        }
        ChunkAccess chunk = getChunk(pos);
        if (chunk.getBlockState(pos) == blockState) {
            return false;
        }
        chunk.setBlockState(pos, blockState, updateFlags);
        written.merge(pos.immutable(), updateFlags, (a, b) -> a | b);
        return true;
    }

    @Override
    public boolean removeBlock(BlockPos pos, boolean movedByPiston) {
        return this.setBlock(pos, getFluidState(pos).createLegacyBlock(), 3);
    }

    /** Level.destroyBlock without its drops and particles: the block goes. */
    @Override
    public boolean destroyBlock(BlockPos pos, boolean dropResources, @Nullable Object breaker, int updateLimit) {
        BlockState state = this.getBlockState(pos);
        return !state.isAir() && this.setBlock(pos, getFluidState(pos).createLegacyBlock(), 3, updateLimit);
    }

    @Override
    public void updateNeighborsAt(BlockPos pos, Block sourceBlock) {
        neighbors.add(pos.immutable());
    }

    // ---- block entities: as a generated chunk's, put into the world's tile entities by the commit ----

    @Override
    public com.futureold.worldgen.world.level.block.entity.@Nullable BlockEntity getBlockEntity(final BlockPos pos) {
        if (isOutsideBuildHeight(pos.getY())) {
            return null;
        }
        return WorldGenRegion26.blockEntity(getChunk(pos), pos);
    }

    @Override
    public boolean addFreshEntity(final com.futureold.worldgen.world.entity.Entity entity) {
        getChunk(SectionPos.blockToSectionCoord(entity.getBlockX()), SectionPos.blockToSectionCoord(entity.getBlockZ())).addEntity(entity);
        return true;
    }

    // ---- ticks: scheduled in the world by the commit ----

    @Override
    public void scheduleTick(BlockPos pos, Block type, int tickDelay) {
        blockTicks.put(pos.immutable(), tickDelay);
    }

    @Override
    public void scheduleTick(BlockPos pos, Fluid type, int tickDelay) {
        fluidTicks.add(pos.immutable());
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks() {
        return (pos, type) -> blockTicks.containsKey(pos);
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks() {
        return (pos, type) -> fluidTicks.contains(pos);
    }

    // ---- into the world ----

    /** Puts what was placed into the world (server thread). */
    public void commit() {
        Set<BlockPos> fluids = new LinkedHashSet<>(fluidTicks);
        for (Map.Entry<BlockPos, Integer> e : written.entrySet()) {
            BlockPos p = e.getKey();
            int x = p.getX(), y = p.getY() + shift, z = p.getZ();
            BlockState s = getBlockState(p);
            LegacyStates.Legacy l = LegacyStates.of(s);
            boolean water = !s.getFluidState().isEmpty() && s.getFluidState().is(FluidTags.WATER);
            boolean holdsWater = false;
            if (water && l != WATER) {
                if (l == LegacyStates.AIR) {
                    l = WATER;
                } else {
                    holdsWater = Waterlog.canHold(l.block, l.meta);
                }
            }
            if (world.getBlock(x, y, z) != l.block || world.getBlockMetadata(x, y, z) != l.meta) {
                world.setBlock(x, y, z, l.block, l.meta, 2);
            }
            if (Waterlog.isWaterlogged(world, x, y, z) != holdsWater
                && (!holdsWater || Waterlog.canWaterlog(world, x, y, z))) {
                Waterlog.setWaterlogged(world, x, y, z, holdsWater);
            }
            if ((e.getValue() & 1) != 0) {
                neighbors.add(p);
            }
            if (l.block.getMaterial().isLiquid()) {
                fluids.add(p);
            }
            if (l.block == net.minecraft.init.Blocks.flower_pot) {
                // a potted plant: LegacyStates.special
                TileEntity te = world.getTileEntity(x, y, z);
                net.minecraft.item.ItemStack plant = LegacyStates.pottedPlant(l.meta);
                if (te instanceof TileEntityFlowerPot pot && plant != null) {
                    pot.func_145964_a(plant.getItem(), plant.getItemDamage());
                    pot.markDirty();
                    world.markBlockForUpdate(x, y, z);
                }
            }
        }
        List<ChunkAccess> touched = new ArrayList<>(chunks.values());
        for (ChunkAccess chunk : touched) {
            Map<Integer, BlockEntities26.Gen> gens = BlockEntities26.of(chunk);
            if (gens == null) {
                continue;
            }
            int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
            for (Map.Entry<Integer, BlockEntities26.Gen> g : gens.entrySet()) {
                int k = g.getKey();
                BlockEntities26.applyLive(world, x0 + (k & 15), (k >> 8) + shift, z0 + (k >> 4 & 15), g.getValue());
            }
        }
        for (BlockPos p : neighbors) {
            int y = p.getY() + shift;
            world.notifyBlocksOfNeighborChange(p.getX(), y, p.getZ(), world.getBlock(p.getX(), y, p.getZ()));
        }
        for (Map.Entry<BlockPos, Integer> t : blockTicks.entrySet()) {
            BlockPos p = t.getKey();
            int y = p.getY() + shift;
            world.scheduleBlockUpdate(p.getX(), y, p.getZ(), world.getBlock(p.getX(), y, p.getZ()), Math.max(1, t.getValue()));
        }
        for (BlockPos p : fluids) {
            wake(world, p.getX(), p.getY() + shift, p.getZ());
        }
        for (ChunkAccess chunk : touched) {
            List<com.futureold.worldgen.nbt.CompoundTag> mobs = Entities26.of(chunk);
            if (mobs != null) {
                Entities26.spawnLive(world, mobs, shift);
            }
        }
    }

    // ---- fluids ----

    /**
     * A still fluid of the world (the world's y) that can flow becomes a flowing one with its tick (BlockStaticLiquid.setNotStationary):
     * a generated chunk's post processing ({@link ChunkProvider26}), 26.3's fluid tick of a placed one.
     */
    static void wake(World world, int x, int y, int z) {
        net.minecraft.block.Block b = world.getBlock(x, y, z);
        if ((b == net.minecraft.init.Blocks.water || b == net.minecraft.init.Blocks.lava) && canFlow(world, x, y, z, b)) {
            net.minecraft.block.Block flowing = b == net.minecraft.init.Blocks.water ? net.minecraft.init.Blocks.flowing_water
                : net.minecraft.init.Blocks.flowing_lava;
            world.setBlock(x, y, z, flowing, world.getBlockMetadata(x, y, z), 2);
            world.scheduleBlockUpdate(x, y, z, flowing, flowing.tickRate(world));
        }
    }

    /**
     * Whether a fluid's tick would change something: below or beside it a block it flows into (not one that stops it,
     * nor its own source), its own fluid lower than a source, or the other fluid (they meet).
     */
    private static boolean canFlow(World world, int x, int y, int z, net.minecraft.block.Block fluid) {
        net.minecraft.block.material.Material own = fluid.getMaterial();
        int[][] sides = { { 0, -1, 0 }, { 1, 0, 0 }, { -1, 0, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };
        for (int[] d : sides) {
            int nx = x + d[0], ny = y + d[1], nz = z + d[2];
            if (Height.isOutside(world, ny)) {
                continue;
            }
            net.minecraft.block.Block n = world.getBlock(nx, ny, nz);
            net.minecraft.block.material.Material m = n.getMaterial();
            if (m.isLiquid()) {
                if (m != own || world.getBlockMetadata(nx, ny, nz) != 0) {
                    return true;
                }
            } else if (!m.blocksMovement() && m != net.minecraft.block.material.Material.portal
                && !(n instanceof net.minecraft.block.BlockDoor) && n != net.minecraft.init.Blocks.standing_sign
                && n != net.minecraft.init.Blocks.ladder && n != net.minecraft.init.Blocks.reeds) {
                // BlockDynamicLiquid.func_149807_p: what does not stop a flow
                return true;
            }
        }
        return false;
    }
}
