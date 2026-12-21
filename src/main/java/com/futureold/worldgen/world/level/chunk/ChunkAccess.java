package com.futureold.worldgen.world.level.chunk;

import java.util.EnumMap;
import java.util.Map;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.QuartPos;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.biome.BiomeResolver;
import com.futureold.worldgen.world.level.biome.NoiseBiomeResolver;
import com.futureold.worldgen.world.level.ChunkPos;
import com.futureold.worldgen.world.level.LevelHeightAccessor;
import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.levelgen.Heightmap;

/** Shim of 26.3's ChunkAccess: block sections, heightmaps, post-processing marks and noise biomes. */
public class ChunkAccess implements LevelHeightAccessor, BiomeResolver {

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final ChunkPos chunkPos;
    private final int minY;
    private final int height;
    private final BlockState[][] sections;
    private final Map<Heightmap.Types, Heightmap> heightmaps = new EnumMap<>(Heightmap.Types.class);
    private final java.util.List<BlockPos> postProcessing = new java.util.ArrayList<>();
    private final java.util.List<com.futureold.worldgen.nbt.CompoundTag> entities = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    /** The block entities generation wrote (a chest's loot table, a spawner's mob), by position (ProtoChunk's). */
    private final Map<BlockPos, com.futureold.worldgen.world.level.block.entity.BlockEntity> blockEntities = new java.util.HashMap<>();
    /** ChunkStatus.heightmapsAfter of the chunk's persisted status: generation's until TERRAIN is done, then the final. */
    private java.util.EnumSet<Heightmap.Types> heightmapsAfter = WORLDGEN_HEIGHTMAPS;

    /** ChunkStatus.WORLDGEN_HEIGHTMAPS and FINAL_HEIGHTMAPS. */
    private static final java.util.EnumSet<Heightmap.Types> WORLDGEN_HEIGHTMAPS = java.util.EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG,
        Heightmap.Types.WORLD_SURFACE_WG);
    private static final java.util.EnumSet<Heightmap.Types> FINAL_HEIGHTMAPS = java.util.EnumSet.of(Heightmap.Types.OCEAN_FLOOR,
        Heightmap.Types.WORLD_SURFACE, Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);

    /** Marks terrain done: later writes update the final heightmaps. */
    public void terrainDone() {
        heightmapsAfter = FINAL_HEIGHTMAPS;
    }

    public ChunkAccess(ChunkPos chunkPos, int minY, int height) {
        this.chunkPos = chunkPos;
        this.minY = minY;
        this.height = height;
        this.sections = new BlockState[height >> 4][];
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public int getMinY() {
        return minY;
    }

    public ChunkPos getPos() {
        return chunkPos;
    }

    public LevelHeightAccessor getHeightAccessorForGeneration() {
        return this;
    }

    public boolean isUpgrading() {
        return false;
    }

    public BlockState getBlockState(final BlockPos pos) {
        return getBlockState(pos.getX(), pos.getY(), pos.getZ());
    }

    public BlockState getBlockState(int x, int y, int z) {
        if (isOutsideBuildHeight(y)) {
            return AIR;
        }
        BlockState[] section = sections[getSectionIndex(y)];
        if (section == null) {
            return AIR;
        }
        BlockState s = section[index(x, y, z)];
        return s == null ? AIR : s;
    }

    public @Nullable BlockState setBlockState(final BlockPos pos, final BlockState state) {
        return setBlockState(pos, state, 3);
    }

    /** As ProtoChunk's: the state at the position, and the heightmaps of its status updated. */
    public @Nullable BlockState setBlockState(final BlockPos pos, final BlockState state, final int flags) {
        int y = pos.getY();
        if (isOutsideBuildHeight(y)) {
            return AIR;
        }
        int si = getSectionIndex(y);
        BlockState[] section = sections[si];
        if (section == null) {
            if (state.isAir()) {
                return state;
            }
            section = sections[si] = new BlockState[4096];
        }
        int i = index(pos.getX(), y, pos.getZ());
        BlockState old = section[i] == null ? AIR : section[i];
        section[i] = state;
        if (!blockEntities.isEmpty() && old.getBlock() != state.getBlock()) {
            // ProtoChunk.setBlockState: another block, its entity goes
            blockEntities.remove(pos);
        }
        int x = pos.getX() & 15;
        int z = pos.getZ() & 15;
        // ProtoChunk.setBlockState: the heightmaps of the persisted status, made if missing
        java.util.EnumSet<Heightmap.Types> toPrime = null;
        for (Heightmap.Types type : heightmapsAfter) {
            Heightmap h = heightmaps.get(type);
            if (h == null) {
                if (toPrime == null) {
                    toPrime = java.util.EnumSet.noneOf(Heightmap.Types.class);
                }
                toPrime.add(type);
            } else {
                h.update(x, y, z, state);
            }
        }
        if (toPrime != null) {
            Heightmap.primeHeightmaps(this, toPrime);
        }
        return old;
    }

    /** As 26.3's LevelChunkSection.setBlockState from doFill: the block only, heightmaps are the caller's. */
    public void setBlockStateRaw(int x, int y, int z, BlockState state) {
        int si = getSectionIndex(y);
        BlockState[] section = sections[si];
        if (section == null) {
            section = sections[si] = new BlockState[4096];
        }
        section[index(x, y, z)] = state;
    }

    /** A section's array (null: only air): x, y, z local, index (y << 8 | z << 4 | x). */
    public @Nullable BlockState[] section(int sectionIndex) {
        return sections[sectionIndex];
    }

    private static int index(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | (x & 15);
    }

    public int getHighestFilledSectionIndex() {
        for (int i = sections.length - 1; i >= 0; i--) {
            if (sections[i] != null) {
                return i;
            }
        }
        return -1;
    }

    @Deprecated
    public int getHighestSectionPosition() {
        int sectionIndex = this.getHighestFilledSectionIndex();
        return sectionIndex == -1 ? this.getMinY() : SectionPos.sectionToBlockCoord(this.getSectionYFromSectionIndex(sectionIndex));
    }

    public void setHeightmap(final Heightmap.Types key, final long[] data) {
        this.getOrCreateHeightmapUnprimed(key).setRawData(this, key, data);
    }

    public Heightmap getOrCreateHeightmapUnprimed(final Heightmap.Types type) {
        return this.heightmaps.computeIfAbsent(type, k -> new Heightmap(this, k));
    }

    public boolean hasPrimedHeightmap(final Heightmap.Types type) {
        return this.heightmaps.get(type) != null;
    }

    public int getHeight(final Heightmap.Types type, final int x, final int z) {
        Heightmap heightmap = this.heightmaps.get(type);
        if (heightmap == null) {
            Heightmap.primeHeightmaps(this, java.util.EnumSet.of(type));
            heightmap = this.heightmaps.get(type);
        }

        return heightmap.getFirstAvailable(x & 15, z & 15) - 1;
    }

    // ---- biomes: 26.3's ChunkAccess and LevelChunkSection (4×4×4 quarts a section) ----

    private Holder<Biome>[] biomes;

    public Holder<Biome> getNoiseBiome(final int quartX, final int quartY, final int quartZ) {
        int quartMinY = QuartPos.fromBlock(this.getMinY());
        int quartMaxY = quartMinY + QuartPos.fromBlock(this.getHeight()) - 1;
        int clampedQuartY = Math.max(quartMinY, Math.min(quartMaxY, quartY));
        int sectionIndex = this.getSectionIndex(QuartPos.toBlock(clampedQuartY));
        return this.biomes[sectionIndex << 6 | (quartX & 3) << 4 | (clampedQuartY & 3) << 2 | (quartZ & 3)];
    }

    /** The noise biomes (index: section << 6 | x << 4 | y << 2 | z), as fillBiomesFromNoise left them. */
    public Holder<Biome>[] biomes() {
        return biomes;
    }

    /** Biomes made before (the same chunk's, kept by the generator). */
    public void setBiomes(Holder<Biome>[] biomes) {
        this.biomes = biomes;
    }

    @SuppressWarnings("unchecked")
    public void fillBiomesFromNoise(final NoiseBiomeResolver biomeResolver) {
        ChunkPos pos = this.getPos();
        int quartMinX = QuartPos.fromBlock(pos.getMinBlockX());
        int quartMinZ = QuartPos.fromBlock(pos.getMinBlockZ());
        LevelHeightAccessor heightAccessor = this.getHeightAccessorForGeneration();
        this.biomes = new Holder[sections.length << 6];

        for (int sectionY = heightAccessor.getMinSectionY(); sectionY <= heightAccessor.getMaxSectionY(); sectionY++) {
            int sectionIndex = this.getSectionIndexFromSectionY(sectionY);
            int quartMinY = QuartPos.fromSection(sectionY);
            for (int x = 0; x < 4; x++) {
                for (int y = 0; y < 4; y++) {
                    for (int z = 0; z < 4; z++) {
                        this.biomes[sectionIndex << 6 | x << 4 | y << 2 | z] = biomeResolver.getNoiseBiome(quartMinX + x, quartMinY + y, quartMinZ + z);
                    }
                }
            }
        }
    }

    /** The biomes of blocks (26.4 keeps them in the chunk): the noise biomes' zoom, as the generator makes it. */
    private @Nullable BiomeResolver biomeZoom;

    /** The zoom of this chunk's noise biomes and its neighbours' (26.4's CachedChunkBiomeResolver of createBiomes). */
    public void setBiomeZoom(final BiomeResolver biomeZoom) {
        this.biomeZoom = biomeZoom;
    }

    /** 26.4's: the biome of a block, its y clamped to the chunk. */
    @Override
    public Holder<Biome> getBiome(final int x, final int y, final int z) {
        int clampedY = Math.max(this.getMinY(), Math.min(this.getMaxY(), y));
        return this.biomeZoom.getBiome(x, clampedY, z);
    }

    private @Nullable LevelChunkSection[] sectionViews;

    /** 26.3's: the section at an index (0 = the lowest). */
    public LevelChunkSection getSection(final int sectionIndex) {
        return this.getSections()[sectionIndex];
    }

    /** 26.4's: every section, the lowest first. */
    public LevelChunkSection[] getSections() {
        if (this.sectionViews == null) {
            LevelChunkSection[] views = new LevelChunkSection[sections.length];
            for (int i = 0; i < views.length; i++) {
                views[i] = LevelChunkSection.of(this, i);
            }
            this.sectionViews = views;
        }
        return this.sectionViews;
    }

    /** Whether the section holding block y has any block. */
    boolean hasSection(final int blockY) {
        return sections[getSectionIndex(blockY)] != null;
    }

    public void markPosForPostProcessing(final BlockPos blockPos) {
        postProcessing.add(blockPos.immutable());
    }

    public java.util.List<BlockPos> postProcessing() {
        return postProcessing;
    }

    /** ProtoChunk.getBlockEntity: the entity generation made for the block at the position, or null. */
    public com.futureold.worldgen.world.level.block.entity.@Nullable BlockEntity getBlockEntity(final BlockPos pos) {
        return blockEntities.get(pos);
    }

    /** ProtoChunk.setBlockEntity. */
    public void setBlockEntity(final com.futureold.worldgen.world.level.block.entity.BlockEntity blockEntity) {
        blockEntities.put(blockEntity.getBlockPos(), blockEntity);
    }

    /** The block entities generation made, by position (the game makes their tile entities: platform/BlockEntities26). */
    public Map<BlockPos, com.futureold.worldgen.world.level.block.entity.BlockEntity> blockEntities() {
        return blockEntities;
    }

    /** ProtoChunk.addEntity: a mob generation placed (a structure's), saved as 26.3 saves it (platform/Entities26). */
    public void addEntity(final com.futureold.worldgen.nbt.CompoundTag tag) {
        entities.add(tag);
    }

    /** ProtoChunk.addEntity: the entity's saved tag, as 26.3 keeps it (not a passenger: its vehicle saves it). */
    public void addEntity(final com.futureold.worldgen.world.entity.Entity entity) {
        if (!entity.isPassenger()) {
            this.addEntity(entity.save());
        }
    }

    /** The mobs generation placed in the chunk (ProtoChunk.getEntities). */
    public java.util.List<com.futureold.worldgen.nbt.CompoundTag> getEntities() {
        return entities;
    }
}
