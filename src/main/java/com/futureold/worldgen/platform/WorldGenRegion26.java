package com.futureold.worldgen.platform;

import java.util.function.Predicate;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.QuartPos;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.util.RandomSource;
import com.futureold.worldgen.world.level.ChunkPos;
import com.futureold.worldgen.world.level.WorldGenLevel;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.biome.BiomeManager;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;
import com.futureold.worldgen.world.level.chunk.ChunkGenerator;
import com.futureold.worldgen.world.level.levelgen.Heightmap;
import com.futureold.worldgen.world.level.material.Fluid;
import com.futureold.worldgen.world.level.material.FluidState;
import com.futureold.worldgen.world.ticks.LevelTickAccess;

/** 26.3 world-gen region of 3x3 chunks for the features step. */
final class WorldGenRegion26 implements WorldGenLevel {

    private static final Identifier WORLDGEN_REGION_RANDOM = Identifier.withDefaultNamespace("worldgen_region_random");

    private final Terrain26 generator;
    private final ChunkAccess[] chunks; // 3×3, [dx + 1 + (dz + 1) * 3]
    private final ChunkAccess center;
    private final int centerX;
    private final int centerZ;
    private final RandomSource random;
    private final BiomeManager biomeManager;
    private final Level level;

    WorldGenRegion26(Terrain26 generator, ChunkAccess[] chunks) {
        this.generator = generator;
        this.chunks = chunks;
        this.center = chunks[4];
        this.centerX = center.getPos().x();
        this.centerZ = center.getPos().z();
        this.random = generator.randomState().getOrCreateRandomFactory(WORLDGEN_REGION_RANDOM).at(center.getPos().getWorldPosition());
        this.biomeManager = new BiomeManager(this::getNoiseBiome, BiomeManager.obfuscateSeed(generator.seed()));
        ChunkSource source = () -> generator;
        this.level = new Level() {

            @Override
            public ChunkSource getChunkSource() {
                return source;
            }

            @Override
            public long getSeed() {
                return generator.seed();
            }
        };
    }

    private Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        ChunkAccess chunk = getChunk(QuartPos.toSection(quartX), QuartPos.toSection(quartZ));
        return chunk != null ? chunk.getNoiseBiome(quartX, quartY, quartZ) : generator.uncachedNoiseBiome(quartX, quartY, quartZ);
    }

    // ---- chunks ----

    @Override
    public @Nullable ChunkAccess getChunk(int chunkX, int chunkZ) {
        int dx = chunkX - centerX;
        int dz = chunkZ - centerZ;
        if (dx < -1 || dx > 1 || dz < -1 || dz > 1) {
            return null;
        }
        return chunks[dx + 1 + (dz + 1) * 3];
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return getChunk(chunkX, chunkZ) != null;
    }

    @Override
    public int getHeight() {
        return center.getHeight();
    }

    @Override
    public int getMinY() {
        return center.getMinY();
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        ChunkAccess chunk = getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
        return chunk == null ? getMinY() : chunk.getHeight(type, x & 15, z & 15) + 1;
    }

    @Override
    public Holder<Biome> getBiome(BlockPos pos) {
        return biomeManager.getBiome(pos);
    }

    @Override
    public int getSeaLevel() {
        return generator.getSeaLevel();
    }

    @Override
    public long getSeed() {
        return generator.seed();
    }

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
        ChunkAccess chunk = getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        return chunk == null ? Blocks.VOID_AIR.defaultBlockState() : chunk.getBlockState(pos);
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

    /** 26.3: the write zone of FEATURES is the chunks next to the centre. */
    @Override
    public boolean ensureCanWrite(BlockPos pos) {
        int dx = SectionPos.blockToSectionCoord(pos.getX()) - centerX;
        int dz = SectionPos.blockToSectionCoord(pos.getZ()) - centerZ;
        return dx >= -1 && dx <= 1 && dz >= -1 && dz <= 1;
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState blockState, int updateFlags, int updateLimit) {
        if (!this.ensureCanWrite(pos)) {
            return false;
        }
        ChunkAccess chunk = this.getChunk(pos);
        chunk.setBlockState(pos, blockState, updateFlags);
        if ((updateFlags & 16) == 0) {
            BlockPos postProcessPos = blockState.getPostProcessPos(this, pos);
            if (postProcessPos != null) {
                this.getChunk(postProcessPos).markPosForPostProcessing(postProcessPos);
            }
        }
        return true;
    }

    @Override
    public boolean removeBlock(BlockPos pos, boolean movedByPiston) {
        return this.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }

    /** 26.3's region: the block goes (its drops are the game's). */
    @Override
    public boolean destroyBlock(BlockPos pos, boolean dropResources, @Nullable Object breaker, int updateLimit) {
        BlockState state = this.getBlockState(pos);
        return !state.isAir() && this.setBlock(pos, Blocks.AIR.defaultBlockState(), 3, updateLimit);
    }

    // ---- block entities: what generation writes into a block's entity is kept in its chunk (BlockEntities26 in the game) ----

    /** Block entity for generation data (loot, spawner, template data), or null. */
    @Override
    public com.futureold.worldgen.world.level.block.entity.@Nullable BlockEntity getBlockEntity(final BlockPos pos) {
        ChunkAccess chunk = getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        return chunk == null ? null : blockEntity(chunk, pos);
    }

    /** {@link #getBlockEntity} in a column (also a loaded world's: LiveLevel26). */
    static com.futureold.worldgen.world.level.block.entity.@Nullable BlockEntity blockEntity(final ChunkAccess chunk, final BlockPos pos) {
        com.futureold.worldgen.world.level.block.entity.BlockEntity blockEntity = chunk.getBlockEntity(pos);
        if (blockEntity != null) {
            return blockEntity;
        }
        BlockState state = chunk.getBlockState(pos);
        if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST)
            || state.is(com.futureold.worldgen.tags.BlockTags.COPPER_CHESTS)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.ChestBlockEntity(pos, state);
        } else if (state.is(Blocks.DISPENSER) || state.is(Blocks.DROPPER)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.DispenserBlockEntity(pos, state);
        } else if (state.is(Blocks.BARREL)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.BarrelBlockEntity(pos, state);
        } else if (state.is(Blocks.HOPPER)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.HopperBlockEntity(pos, state);
        } else if (state.is(Blocks.DECORATED_POT)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.DecoratedPotBlockEntity(pos, state);
        } else if (state.is(Blocks.SPAWNER)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.SpawnerBlockEntity(pos, state);
        } else if (state.is(Blocks.TRIAL_SPAWNER)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.TrialSpawnerBlockEntity(pos, state);
        } else if (state.is(Blocks.VAULT)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.vault.VaultBlockEntity(pos, state);
        } else if (state.is(Blocks.SUSPICIOUS_SAND) || state.is(Blocks.SUSPICIOUS_GRAVEL)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.BrushableBlockEntity(pos, state);
        } else if (state.is(Blocks.BEE_NEST) || state.is(Blocks.BEEHIVE)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.BeehiveBlockEntity(pos, state);
        } else if (state.is(com.futureold.worldgen.tags.BlockTags.BANNERS)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.BannerBlockEntity(pos, state);
        } else if (state.is(Blocks.FURNACE)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.FurnaceBlockEntity(pos, state);
        } else if (state.is(Blocks.END_GATEWAY)) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.TheEndGatewayBlockEntity(pos, state);
        } else if (state.getBlock() instanceof com.futureold.worldgen.world.level.block.AbstractSkullBlock) {
            blockEntity = new com.futureold.worldgen.world.level.block.entity.SkullBlockEntity(pos, state);
        } else if (state.is(Blocks.BREWING_STAND) || state.getBlock() instanceof com.futureold.worldgen.world.level.block.SignBlock) {
            // only a template's data (a brewing stand's items, a sign's text: the igloo's)
            blockEntity = new com.futureold.worldgen.world.level.block.entity.BlockEntity(pos, state);
        } else {
            return null;
        }
        chunk.setBlockEntity(blockEntity);
        return blockEntity;
    }

    // ---- mobs: a structure's, kept in their chunk as 26.3's proto chunk keeps them (Entities26 in the game) ----

    /** 26.3's WorldGenRegion.addFreshEntity: a template's mob, a mineshaft's chest minecart. */
    @Override
    public boolean addFreshEntity(final com.futureold.worldgen.world.entity.Entity entity) {
        int xc = SectionPos.blockToSectionCoord(entity.getBlockX());
        int zc = SectionPos.blockToSectionCoord(entity.getBlockZ());
        ChunkAccess chunk = this.getChunk(xc, zc);
        if (chunk != null) {
            chunk.addEntity(entity);
        }
        return true;
    }

    // ---- ticks: kept for the game (fluids through postProcessing, as 26.3 wakes them) ----

    @Override
    public void scheduleTick(BlockPos pos, Block type, int tickDelay) {
        ChunkAccess chunk = getChunk(pos);
        if (chunk != null) {
            chunk.markPosForPostProcessing(pos);
        }
    }

    @Override
    public void scheduleTick(BlockPos pos, Fluid type, int tickDelay) {
        ChunkAccess chunk = getChunk(pos);
        if (chunk != null) {
            chunk.markPosForPostProcessing(pos);
        }
    }

    @Override
    public LevelTickAccess<Block> getBlockTicks() {
        return (pos, type) -> false;
    }

    @Override
    public LevelTickAccess<Fluid> getFluidTicks() {
        return (pos, type) -> false;
    }
}
