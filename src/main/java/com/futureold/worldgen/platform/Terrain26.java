package com.futureold.worldgen.platform;

import java.util.Set;

import com.futureold.worldgen.SharedConstants;
import com.futureold.worldgen.world.level.levelgen.placement.PlacedFeature;
import com.futureold.worldgen.world.level.levelgen.placement.FeaturePlacer;
import com.futureold.worldgen.world.level.levelgen.XoroshiroRandomSource;
import com.futureold.worldgen.world.level.levelgen.GenerationStep;
import com.futureold.worldgen.world.level.biome.FeatureSorter;
import com.futureold.worldgen.world.level.WorldGenLevel;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.core.HolderSet;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.QuartPos;
import com.futureold.worldgen.core.registries.Registries;
import com.futureold.worldgen.world.level.chunk.CarvingMask;
import com.futureold.worldgen.world.level.levelgen.LegacyRandomSource;
import com.futureold.worldgen.world.level.levelgen.RandomSupport;
import com.futureold.worldgen.world.level.levelgen.WorldgenRandom;
import com.futureold.worldgen.world.level.levelgen.carver.WorldCarver;
import com.futureold.worldgen.world.level.ChunkPos;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.biome.BiomeManager;
import com.futureold.worldgen.world.level.biome.BiomeSource;
import com.futureold.worldgen.world.level.biome.Climate;
import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;
import com.futureold.worldgen.world.level.StructureManager;
import com.futureold.worldgen.world.level.chunk.ChunkGenerator;
import com.futureold.worldgen.world.level.dimension.DimensionType;
import com.futureold.worldgen.world.level.levelgen.Aquifer;
import com.futureold.worldgen.world.level.levelgen.Heightmap;
import com.futureold.worldgen.world.level.levelgen.NoiseChunk;
import com.futureold.worldgen.world.level.levelgen.NoiseGeneratorSettings;
import com.futureold.worldgen.world.level.levelgen.NoiseSettings;
import com.futureold.worldgen.world.level.levelgen.NoiseSpawnFinder;
import com.futureold.worldgen.world.level.levelgen.RandomState;
import com.futureold.worldgen.world.level.levelgen.Beardifier;
import com.futureold.worldgen.world.level.levelgen.ChunkTerrainBuilder;
import com.futureold.worldgen.world.level.levelgen.NoiseColumn;
import com.futureold.worldgen.world.level.levelgen.VerticalAnchor;
import com.futureold.worldgen.world.level.biome.NoiseBiomeResolver;
import com.futureold.worldgen.world.level.LevelHeightAccessor;
import com.futureold.worldgen.util.context.ContextMap;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensityBufferPool;
import com.futureold.worldgen.world.level.levelgen.densityfunction.DensityVolume;
import com.futureold.worldgen.world.level.levelgen.densityfunction.SamplerContext;
import com.google.gson.JsonElement;

/**
 * The overworld of 26.3 for a seed, as its chunk statuses BIOMES and NOISE (26.4: noise, surface and carvers in one pass):
 * {@code ChunkGenerator.doCreateBiomes}, {@code NoiseBasedChunkGenerator}'s {@code createFluidPicker}, {@code buildTerrain},
 * {@code generateCarvingMask} and {@code getBaseColumn}, copied as they are over the ported classes, until the ChunkGenerator stage ports those classes whole. A pure function of the
 * seed and the chunk, safe in any thread. A dimension of 26.3's world preset "normal" ({@link Dimension}: the
 * overworld, the Nether, the End): its generator's settings and biome source, its dimension type's height (the
 * chunk's; the noise's is the settings'); a biome of a neighbouring chunk (26.3's region keeps its chunks' biomes) is
 * the same resolver's.
 */
public final class Terrain26 implements ChunkGenerator {

    static {
        // as 26.3's Bootstrap: the registries (with Fluids and Blocks) before anything naming a block
        com.futureold.worldgen.core.registries.BuiltInRegistries.bootstrap();
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** A dimension of world_preset/normal.json (its generator, its dimension type). */
    public enum Dimension {
        OVERWORLD("minecraft:overworld"),
        NETHER("minecraft:the_nether"),
        END("minecraft:the_end");

        public final String id;

        Dimension(String id) {
            this.id = id;
        }
    }

    private final long seed;
    private final Dimension dimension;
    /** The overworld of a world of 0…255 ({@link LowWorld}). */
    private final boolean low;
    /** The dimension type's min_y and height: a chunk's (26.3's proto chunk is the level's height). */
    private final int levelMinY, levelHeight;
    private final NoiseGeneratorSettings settings;
    private final RandomState randomState;
    private final BiomeSource biomeSource;
    private final Aquifer.FluidPicker globalFluidPicker;
    private final NoiseBiomeResolver uncachedBiomeResolver;
    private final Set<Holder<Biome>> possibleBiomes;
    private final Structures26 structures;
    /**
     * Chunks' noise biomes, as 26.3's region keeps its chunks' (status BIOMES): made once, then read by the chunk and
     * its neighbours. A pure function of the position, so dropping them (when there are too many) only costs time.
     */
    private final java.util.concurrent.ConcurrentHashMap<Long, Holder<Biome>[]> chunkBiomes = new java.util.concurrent.ConcurrentHashMap<>();

    public Terrain26(long seed) {
        this(seed, Dimension.OVERWORLD);
    }

    public Terrain26(long seed, Dimension dimension) {
        this(seed, dimension, false);
    }

    /** low: the overworld of a world of 0…255 ({@link LowWorld}); the Nether and the End are 0…255 anyway. */
    public Terrain26(long seed, Dimension dimension, boolean low) {
        this.seed = seed;
        this.dimension = dimension;
        this.low = low && dimension == Dimension.OVERWORLD;
        com.google.gson.JsonObject level = presetDimension(dimension);
        com.google.gson.JsonObject generator = level.getAsJsonObject("generator");
        com.google.gson.JsonObject type = DataPack.read("minecraft", "dimension_type/"
            + com.futureold.worldgen.resources.Identifier.parse(level.get("type").getAsString()).getPath() + ".json").getAsJsonObject();
        this.levelMinY = this.low ? LowWorld.MIN_Y : type.get("min_y").getAsInt();
        this.levelHeight = this.low ? LowWorld.HEIGHT : type.get("height").getAsInt();
        this.settings = WorldgenRegistries.registry(Registries.NOISE_SETTINGS).getValueOrThrow(
            com.futureold.worldgen.resources.ResourceKey.create(Registries.NOISE_SETTINGS,
                com.futureold.worldgen.resources.Identifier.parse(this.low ? LowWorld.SETTINGS : generator.get("settings").getAsString())));
        this.randomState = RandomState.createForGenerator(WorldgenRegistries.registry(Registries.NOISE), seed, this,
            LevelHeightAccessor.create(levelMinY, levelHeight));
        this.biomeSource = BiomeSource.CODEC.decodeJson(generator.get("biome_source"))
            .getOrThrow(m -> new IllegalStateException("Bad biome source: " + m));
        this.globalFluidPicker = createFluidPicker(settings, this.low);
        this.uncachedBiomeResolver = biomeSource.createUncachedResolver(randomState);
        this.possibleBiomes = biomeSource.possibleBiomes();
        this.featuresPerStep = com.google.common.base.Suppliers.memoize(
            () -> FeatureSorter.buildFeaturesPerStep(java.util.List.copyOf(this.biomeSource.possibleBiomes()), b -> this.getBiomeGenerationSettings(b).features(), true)
        );
        this.structures = new Structures26(this);
    }

    /** The structures of the world (STRUCTURE_STARTS, STRUCTURE_REFERENCES, their part of FEATURES, locate). */
    public Structures26 structures() {
        return structures;
    }

    /** The world is unloaded: what is kept by chunk goes. */
    void clearCaches() {
        chunkBiomes.clear();
        carverBiomes.clear();
        structures.clearCaches();
    }

    /** world_preset/normal.json: dimensions.<the dimension> (its type and generator: settings, biome_source). */
    private static com.google.gson.JsonObject presetDimension(Dimension dimension) {
        JsonElement preset = DataPack.read("minecraft", "worldgen/world_preset/normal.json");
        return preset.getAsJsonObject().getAsJsonObject("dimensions").getAsJsonObject(dimension.id);
    }

    public Dimension dimension() {
        return dimension;
    }

    /** The dimension type's min_y: a chunk's bottom. */
    public int levelMinY() {
        return levelMinY;
    }

    /** The dimension type's height: a chunk's. */
    public int levelHeight() {
        return levelHeight;
    }

    public NoiseGeneratorSettings settings() {
        return settings;
    }

    public RandomState randomState() {
        return randomState;
    }

    public BiomeSource biomeSource() {
        return biomeSource;
    }

    // ---- ChunkGenerator ----

    @Override
    public int getMinY() {
        return settings.noiseSettings().minY();
    }

    @Override
    public int getGenDepth() {
        return settings.noiseSettings().height();
    }

    @Override
    public int getSeaLevel() {
        return settings.seaLevel();
    }

    @Override
    public boolean isLow() {
        return low;
    }

    // NoiseBasedChunkGenerator.createFluidPicker (the lava's level -54, in the low world its place there)
    private static Aquifer.FluidPicker createFluidPicker(final NoiseGeneratorSettings settings, final boolean low) {
        final int lavaLevel = low ? LowWorld.LAVA_LEVEL : -54;
        Aquifer.FluidStatus lavaStatus = new Aquifer.FluidStatus(lavaLevel, Blocks.LAVA.defaultBlockState());
        int seaLevel = settings.seaLevel();
        Aquifer.FluidStatus seaStatus = new Aquifer.FluidStatus(seaLevel, settings.defaultFluid());
        Aquifer.FluidStatus emptyStatus = new Aquifer.FluidStatus(DimensionType.MIN_Y * 2, Blocks.AIR.defaultBlockState());
        Aquifer.FluidPicker picker = (x, y, z) -> {
            if (SharedConstants.DEBUG_DISABLE_FLUID_GENERATION) {
                return emptyStatus;
            } else {
                return y < Math.min(lavaLevel, seaLevel) ? lavaStatus : seaStatus;
            }
        };
        return !low ? picker : new Aquifer.FluidPicker() {

            @Override
            public int lavaAquifers() {
                return LowWorld.LAVA_AQUIFERS;
            }

            @Override
            public Aquifer.FluidStatus computeFluid(int x, int y, int z) {
                return picker.computeFluid(x, y, z);
            }
        };
    }

    /** NoiseBasedChunkGenerator.getOrigin: the chunk 26.3 puts a new world's spawn in (spawn targets of the noise). */
    public ChunkPos getOrigin() {
        SamplerContext samplerContext = SamplerContext.builder().enableCaches().build();
        return ChunkPos.containing(NoiseSpawnFinder.findSpawnPosition(settings.spawnTarget(), randomState.samplersWithContext(samplerContext)));
    }

    /** The biome at a block, as 26.3's level gives it (the noise biome, zoomed by BiomeManager). */
    public Holder<Biome> biomeAt(int x, int y, int z) {
        return new BiomeManager(this::noiseBiome, BiomeManager.obfuscateSeed(seed)).getBiome(x, y, z);
    }

    /** WorldGenRegion's noise biome outside the chunk: the uncached resolver, at the height a chunk keeps. */
    private Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
        int quartMinY = QuartPos.fromBlock(getMinY());
        int quartMaxY = quartMinY + QuartPos.fromBlock(getGenDepth()) - 1;
        return uncachedBiomeResolver.getNoiseBiome(quartX, Math.max(quartMinY, Math.min(quartMaxY, quartY)), quartZ);
    }

    /**
     * The chunk as 26.4 has it after NOISE (NoiseBasedChunkGenerator.buildTerrain: noise, surface and carvers in one
     * pass), then its heightmaps (ChunkStatusTasks.generateNoise: FINAL_HEIGHTMAPS primed, the surfaces copied to the
     * _WG ones).
     */
    public ChunkAccess buildTerrain(int chunkX, int chunkZ) {
        ChunkAccess chunk = new ChunkAccess(new ChunkPos(chunkX, chunkZ), levelMinY, levelHeight);
        chunk.setBiomes(biomesOf(chunkX, chunkZ));
        // ChunkGenerator.createBiomes: the chunk's per-block biomes, the zoom of its noise biomes and its region's
        chunk.setBiomeZoom(new BiomeManager(regionBiomes(chunk), BiomeManager.obfuscateSeed(seed)));
        NoiseSettings noiseSettings = settings.noiseSettings().clampToHeightAccessor(chunk.getHeightAccessorForGeneration());
        if (noiseSettings.height() > 0 && !SharedConstants.debugVoidTerrain(chunk.getPos())) {
            ChunkPos pos = chunk.getPos();
            DensityVolume volume = new DensityVolume(16, noiseSettings.height(), 16, pos.getMinBlockX(), noiseSettings.minY(), pos.getMinBlockZ());
            ContextMap chunkSamplerFields = ContextMap.builder().set(Beardifier.CONTEXT_KEY, structures.beardifier(pos)).build();
            try (NoiseChunk noiseChunk = createNoiseChunk(volume, chunkSamplerFields)) {
                CarvingMask carvingMask = this.generateCarvingMask(chunk, chunk.getHeightAccessorForGeneration(), randomState.verticalAnchors());
                // every biome of the source as the possible ones (26.4: those of the 3x3 chunks; a larger set only
                // keeps more rules in play, it does not change what they place)
                ChunkTerrainBuilder terrainBuilder = new ChunkTerrainBuilder(
                    randomState, noiseChunk.cachingSamplers(), noiseChunk.volumeWithBlocks(), settings.materialRule().value(), chunk, possibleBiomes
                );
                terrainBuilder.fillChunk(chunk, noiseChunk, carvingMask);
            }
        }
        chunk.terrainDone();
        Heightmap.primeHeightmaps(chunk, FINAL_HEIGHTMAPS);
        Heightmap.copyHeightmap(chunk, Heightmap.Types.WORLD_SURFACE, Heightmap.Types.WORLD_SURFACE_WG);
        Heightmap.copyHeightmap(chunk, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.OCEAN_FLOOR_WG);
        return chunk;
    }

    // ChunkStatus.FINAL_HEIGHTMAPS
    private static final java.util.EnumSet<Heightmap.Types> FINAL_HEIGHTMAPS = java.util.EnumSet.of(
        Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE, Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES
    );

    // NoiseBasedChunkGenerator.createNoiseChunk
    private NoiseChunk createNoiseChunk(final DensityVolume chunkVolume, final ContextMap chunkSamplerFields) {
        return new NoiseChunk(randomState, chunkVolume, chunkSamplerFields, settings.noiseRouter().finalDensity(), settings.aquifers().orElse(null),
            this.globalFluidPicker);
    }

    // NoiseBasedChunkGenerator.generateCarvingMask (the carver biome of a source chunk kept like ChunkAccess.carverBiome;
    // no blender)
    private CarvingMask generateCarvingMask(final ChunkAccess chunk, final LevelHeightAccessor heightAccessor,
        final VerticalAnchor.Context verticalAnchorContext) {
        if (SharedConstants.DEBUG_DISABLE_CARVERS) {
            return null;
        }

        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
        int range = 8;
        ChunkPos pos = chunk.getPos();
        int protectedBlocksOnTop = chunk.isUpgrading() ? 0 : 7;
        int minY = Math.max(verticalAnchorContext.minY(), heightAccessor.getMinY()) + 1;
        int maxY = Math.min(verticalAnchorContext.maxY(), heightAccessor.getMaxY()) - protectedBlocksOnTop;
        CarvingMask mask = new CarvingMask(minY, maxY);
        // the carvers' own heights are picked in 26.4's (LowWorld)
        VerticalAnchor.Context placing = VerticalAnchor.Context.placing(this, heightAccessor);

        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                ChunkPos sourcePos = new ChunkPos(pos.x() + dx, pos.z() + dz);
                Iterable<Holder<WorldCarver>> carvers = carverBiome(this.uncachedBiomeResolver, sourcePos).getGenerationSettings().getCarvers();
                int index = 0;

                for (Holder<WorldCarver> carverHolder : carvers) {
                    WorldCarver carver = carverHolder.value();
                    random.setLargeFeatureSeed(randomState.seed() + index, sourcePos.x(), sourcePos.z());
                    if (carver.isStartChunk(random)) {
                        carver.carve(low ? placing : verticalAnchorContext, random, chunk.getPos(), sourcePos, mask);
                    }

                    index++;
                }
            }
        }

        return mask.isEmpty() ? null : mask;
    }

    /** Carver biomes of source chunks, as each chunk keeps its own (ChunkAccess.carverBiome): a pure function. */
    private final java.util.concurrent.ConcurrentHashMap<Long, Biome> carverBiomes = new java.util.concurrent.ConcurrentHashMap<>();

    // NoiseBasedChunkGenerator.getBiomeGenerationSettingsForCarver
    private Biome carverBiome(final NoiseBiomeResolver biomeResolver, final ChunkPos sourcePos) {
        long key = (long) sourcePos.x() << 32 | sourcePos.z() & 0xFFFFFFFFL;
        Biome b = carverBiomes.get(key);
        if (b == null) {
            int quartX = QuartPos.fromBlock(sourcePos.getMinBlockX());
            int quartZ = QuartPos.fromBlock(sourcePos.getMinBlockZ());
            b = biomeResolver.getNoiseBiome(quartX, QuartPos.fromBlock(low ? LowWorld.y(0) : 0), quartZ).value();
            if (carverBiomes.size() > 65536) {
                carverBiomes.clear();
            }
            carverBiomes.put(key, b);
        }
        return b;
    }

    /** The chunk's noise biomes (made by doCreateBiomes once). */
    private Holder<Biome>[] biomesOf(int chunkX, int chunkZ) {
        long key = (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
        Holder<Biome>[] b = chunkBiomes.get(key);
        if (b == null) {
            ChunkAccess c = new ChunkAccess(new ChunkPos(chunkX, chunkZ), levelMinY, levelHeight);
            doCreateBiomes(c);
            b = c.biomes();
            if (chunkBiomes.size() > 16384) {
                chunkBiomes.clear();
            }
            chunkBiomes.put(key, b);
        }
        return b;
    }

    // ChunkGenerator.doCreateBiomes
    private void doCreateBiomes(final ChunkAccess protoChunk) {
        DensityBufferPool bufferPool = randomState.acquireDensityBufferPool();

        try {
            Climate.Sampler climateSampler = randomState.createClimateSampler(SamplerContext.builder().enableCaches().useBufferArena(bufferPool).build());
            ChunkPos pos = protoChunk.getPos();
            NoiseBiomeResolver biomeResolver = this.biomeSource
                .createResolverForChunk(
                    climateSampler,
                    QuartPos.fromBlock(pos.getMinBlockX()),
                    QuartPos.fromBlock(protoChunk.getMinY()),
                    QuartPos.fromBlock(pos.getMinBlockZ()),
                    QuartPos.fromBlock(16),
                    QuartPos.fromBlock(protoChunk.getHeight()),
                    QuartPos.fromBlock(16)
                );
            protoChunk.fillBiomesFromNoise(biomeResolver);
        } finally {
            randomState.releaseDensityBufferPool(bufferPool);
        }
    }

    /**
     * The noise biomes around a chunk as its region has them: the chunk's own, and its neighbours' quarts (BiomeManager
     * looks one quart out) made once each by the resolver, kept in an array (a quart ring 6×6 around, every height).
     */
    private NoiseBiomeResolver regionBiomes(final ChunkAccess chunk) {
        final int ownX = chunk.getPos().x();
        final int ownZ = chunk.getPos().z();
        @SuppressWarnings("unchecked")
        final Holder<Biome>[][] around = new Holder[9][];
        return (qx, qy, qz) -> {
            int cx = QuartPos.toSection(qx);
            int cz = QuartPos.toSection(qz);
            if (cx == ownX && cz == ownZ) {
                return chunk.getNoiseBiome(qx, qy, qz);
            }
            int dx = cx - ownX + 1;
            int dz = cz - ownZ + 1;
            if (dx < 0 || dx > 2 || dz < 0 || dz > 2) {
                return noiseBiome(qx, qy, qz);
            }
            Holder<Biome>[] b = around[dx * 3 + dz];
            if (b == null) {
                around[dx * 3 + dz] = b = biomesOf(cx, cz);
            }
            // ChunkAccess.getNoiseBiome over the neighbour's biomes
            int quartMinY = QuartPos.fromBlock(chunk.getMinY());
            int quartMaxY = quartMinY + QuartPos.fromBlock(chunk.getHeight()) - 1;
            int clampedQuartY = Math.max(quartMinY, Math.min(quartMaxY, qy));
            int sectionIndex = chunk.getSectionIndex(QuartPos.toBlock(clampedQuartY));
            return b[sectionIndex << 6 | (qx & 3) << 4 | (clampedQuartY & 3) << 2 | (qz & 3)];
        };
    }

    // ---- NoiseBasedChunkGenerator.getBaseColumn: a column from the noise alone (structures on the surface: villages,
    // ruined portals; ChunkGenerator.getFirstFreeHeight reads it) ----

    @Override
    public NoiseColumn getBaseColumn(final int blockX, final int blockZ, final LevelHeightAccessor heightAccessor, final RandomState randomState) {
        NoiseSettings noiseSettings = this.settings.noiseSettings().clampToHeightAccessor(heightAccessor);
        if (noiseSettings.height() <= 0) {
            return new NoiseColumn(noiseSettings.minY(), 0);
        }

        DensityVolume volume = new DensityVolume(1, noiseSettings.height(), 1, blockX, noiseSettings.minY(), blockZ);

        try (NoiseChunk noiseChunk = new NoiseChunk(randomState, volume, ContextMap.EMPTY, settings.noiseRouter().finalDensity(),
            settings.aquifers().orElse(null), this.globalFluidPicker)) {
            return noiseChunk.prepareColumn(0, 0);
        }
    }

    // ---- FEATURES: 26.3's ChunkGenerator.applyBiomeDecoration (structures: the ported ones, Structures26) ----

    private final com.google.common.base.Supplier<java.util.List<FeatureSorter.StepFeatureData>> featuresPerStep;

    /** The noise biome at quart coordinates outside any chunk of a region (26.3's uncached resolver). */
    public Holder<Biome> uncachedNoiseBiome(int quartX, int quartY, int quartZ) {
        return noiseBiome(quartX, quartY, quartZ);
    }

    public long seed() {
        return seed;
    }

    // ---- the column's biome (docs/world-compat.md): one function for the chunk's biome array and the world's chunk
    // manager, without the chunk ----

    /**
     * Quart columns asked: (quartX & 0xFFFFFF) << 32 | (quartZ & 0xFFFFFF) << 8 | the biome's 1.7.10 id, and bit 63;
     * lossy (a pure function of the position), shared by the worker threads and the server's.
     */
    private final java.util.concurrent.atomic.AtomicLongArray columnCache = new java.util.concurrent.atomic.AtomicLongArray(1 << 16);

    /**
     * 26.3's biome of a quart column as the 1.7.10 id of its {@link LegacyBiome}: the noise biome at the column's
     * preliminary surface (the noise router's preliminary_surface_level, which 26.3's surface rules and aquifers read),
     * so a cave biome under the surface is not the column's, as the top block's biome was; the Nether's and the End's
     * sources read no height. A quart's 4×4 columns have one, as 26.3's biomes and 1.7.10's GenLayer.
     */
    public int columnBiomeId(int quartX, int quartZ) {
        long key = (long) (quartX & 0xFFFFFF) << 32 | (long) (quartZ & 0xFFFFFF) << 8;
        int slot = (quartX * 0x9E3779B1 ^ quartZ * 0x85EBCA6B) >>> 16;
        long e = columnCache.get(slot);
        if (e < 0 && (e & 0x7FFFFFFFFFFFFF00L) == key) {
            return (int) (e & 255);
        }
        Holder<Biome> biome;
        if (dimension == Dimension.OVERWORLD) {
            int x = QuartPos.toBlock(quartX), z = QuartPos.toBlock(quartZ);
            float surface = randomState.sampleBlockValueUncached(randomState.materialSystem().preliminarySurfaceFunction(), x, 0, z);
            biome = noiseBiome(quartX, QuartPos.fromBlock(com.futureold.worldgen.util.Mth.floor(surface)), quartZ);
        } else {
            biome = noiseBiome(quartX, QuartPos.fromBlock(getMinY()), quartZ);
        }
        int id = Biomes3D.id(biome) & 255;
        columnCache.set(slot, Long.MIN_VALUE | key | id);
        return id;
    }

    /** The 26.3 biome of a block's column ({@link #columnBiomeId}). */
    public LegacyBiome columnBiome(int x, int z) {
        return LegacyBiome.byId(columnBiomeId(x >> 2, z >> 2));
    }

    // ---- the biome other mods see (docs/world-compat.md): the column's vanilla pair by its land ----

    /** The land around a chunk, as 1.7.10's biomes promise it by their rootHeight and heightVariation. */
    public enum Land {
        /** Low and even, or under the sea: what the biome's name says. */
        FLAT,
        /** Even, but above {@link #HIGH_Y}: a plateau. */
        HIGH,
        /** The land differs by {@link #STEEP_RELIEF} blocks or more from a chunk to the next. */
        STEEP
    }

    /** The average top block from which an even land is high: 1.7.10's flat biomes end about there. */
    private static final int HIGH_Y = 76;
    /** The difference of the highest and the lowest of the middles of 3×3 chunks from which a land is steep. */
    private static final int STEEP_RELIEF = 16;

    /** Chunks asked: bit 63, (cx & 0x3FFFFF) << 34 | (cz & 0x3FFFFF) << 12 | a value; lossy, as {@link #columnCache}. */
    private final java.util.concurrent.atomic.AtomicLongArray topCache = new java.util.concurrent.atomic.AtomicLongArray(1 << 14);
    private final java.util.concurrent.atomic.AtomicLongArray landCache = new java.util.concurrent.atomic.AtomicLongArray(1 << 12);

    private static long chunkKey(int cx, int cz) {
        return Long.MIN_VALUE | (long) (cx & 0x3FFFFF) << 34 | (long) (cz & 0x3FFFFF) << 12;
    }

    private static int chunkSlot(int cx, int cz, int length) {
        return (cx * 0x9E3779B1 ^ Integer.rotateLeft(cz * 0x85EBCA6B, 13)) >>> 8 & length - 1;
    }

    /** The top block of the noise (land or water, without features) in a chunk's middle column, at least the sea's. */
    private int middleTop(int cx, int cz) {
        long key = chunkKey(cx, cz);
        int slot = chunkSlot(cx, cz, topCache.length());
        long e = topCache.get(slot);
        if ((e & ~0xFFFL) == key) {
            return (int) (e & 0xFFF);
        }
        int top = Math.max(getSeaLevel() - 1, getFirstOccupiedHeight((cx << 4) + 8, (cz << 4) + 8,
            com.futureold.worldgen.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
            LevelHeightAccessor.create(levelMinY, levelHeight), randomState));
        topCache.set(slot, key | top);
        return top;
    }

    /**
     * The land around a chunk of the overworld: by the noise at the middles of the 3×3 chunks around, so that it is the
     * same before the chunks are made and after. A quarter of a millisecond a chunk (the middles are shared).
     */
    public Land land(int cx, int cz) {
        if (dimension != Dimension.OVERWORLD) {
            return Land.FLAT;
        }
        long key = chunkKey(cx, cz);
        int slot = chunkSlot(cx, cz, landCache.length());
        long e = landCache.get(slot);
        if ((e & ~0xFFFL) == key) {
            return Land.values()[(int) (e & 0xFFF)];
        }
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, sum = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int top = middleTop(cx + dx, cz + dz);
                min = Math.min(min, top);
                max = Math.max(max, top);
                sum += top;
            }
        }
        Land land = max - min >= STEEP_RELIEF ? Land.STEEP : sum > HIGH_Y * 9 ? Land.HIGH : Land.FLAT;
        landCache.set(slot, key | land.ordinal());
        return land;
    }

    /**
     * The 1.7.10 biome other mods see in a quart column: the vanilla pair of its 26.3 biome for its land
     * ({@link VanillaBiomes#of}). One function for the chunks' biome arrays and the world's chunk manager.
     */
    public net.minecraft.world.biome.BiomeGenBase vanillaBiome(int quartX, int quartZ) {
        LegacyBiome b = LegacyBiome.byId(columnBiomeId(quartX, quartZ));
        return b == null ? net.minecraft.world.biome.BiomeGenBase.plains
            : VanillaBiomes.of(b.vanilla, land(quartX >> 2, quartZ >> 2));
    }

    public void applyBiomeDecoration(final WorldGenLevel level, final ChunkAccess chunk) {
        StructureManager structureManager = structures.manager();
        ChunkPos centerPos = chunk.getPos();
        SectionPos sectionPos = SectionPos.of(centerPos, level.getMinSectionY());
        BlockPos origin = sectionPos.origin();
        java.util.List<FeatureSorter.StepFeatureData> featureList = this.featuresPerStep.get();
        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(RandomSupport.generateUniqueSeed()));
        long decorationSeed = random.setDecorationSeed(level.getSeed(), origin.getX(), origin.getZ());
        Set<Holder<Biome>> possibleBiomes = new java.util.HashSet<>();
        ChunkPos.rangeClosed(sectionPos.chunk(), 1).forEach(chunkPos -> {
            ChunkAccess chunkInRange = level.getChunk(chunkPos.x(), chunkPos.z());
            // 26.3: every section's biomes (LevelChunkSection.getBiomes().getAll)
            for (Holder<Biome> biome : chunkInRange.biomes()) {
                if (biome != null) {
                    possibleBiomes.add(biome);
                }
            }
        });
        possibleBiomes.retainAll(this.biomeSource.possibleBiomes());
        int featureStepCount = featureList.size();
        FeaturePlacer placer = new FeaturePlacer(level, this);
        int generationSteps = Math.max(GenerationStep.Decoration.values().length, featureStepCount);

        for (int stepIndex = 0; stepIndex < generationSteps; stepIndex++) {
            if (structureManager.shouldGenerateStructures()) {
                structures.placeStep(level, chunk, structureManager, random, decorationSeed, stepIndex);
            }

            if (stepIndex < featureStepCount) {
                java.util.Set<Integer> possibleFeaturesThisStep = new java.util.HashSet<>();

                for (Holder<Biome> biome : possibleBiomes) {
                    java.util.List<HolderSet<PlacedFeature>> featuresInBiome = this.getBiomeGenerationSettings(biome).features();
                    if (stepIndex < featuresInBiome.size()) {
                        HolderSet<PlacedFeature> featuresInBiomeThisStep = featuresInBiome.get(stepIndex);
                        FeatureSorter.StepFeatureData stepFeatureData = featureList.get(stepIndex);
                        featuresInBiomeThisStep.stream()
                            .map(Holder::value)
                            .forEach(feature -> possibleFeaturesThisStep.add(stepFeatureData.indexMapping().applyAsInt(feature)));
                    }
                }

                int[] indexArray = possibleFeaturesThisStep.stream().mapToInt(Integer::intValue).sorted().toArray();
                FeatureSorter.StepFeatureData stepFeatureData = featureList.get(stepIndex);

                for (int globalIndexOfFeature : indexArray) {
                    PlacedFeature feature = stepFeatureData.features().get(globalIndexOfFeature);
                    random.setFeatureSeed(decorationSeed, globalIndexOfFeature, stepIndex);
                    try {
                        placer.placeWithBiomeCheck(feature, random, origin);
                    } catch (RuntimeException e) {
                        // 26.3 crashes the game here; the port logs the feature it cannot place yet, once
                        FeatureErrors.report(feature, e);
                    }
                }
            }
        }
    }
}

