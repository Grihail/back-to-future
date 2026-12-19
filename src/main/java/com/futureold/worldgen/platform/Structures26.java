package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.futureold.worldgen.annotations.Nullable;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.core.registries.Registries;
import com.futureold.worldgen.datafixers.util.Pair;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.world.entity.MobCategory;
import com.futureold.worldgen.world.level.ChunkPos;
import com.futureold.worldgen.world.level.LevelHeightAccessor;
import com.futureold.worldgen.world.level.StructureManager;
import com.futureold.worldgen.world.level.WorldGenLevel;
import com.futureold.worldgen.world.level.biome.Climate;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;
import com.futureold.worldgen.world.level.chunk.ChunkGeneratorStructureState;
import com.futureold.worldgen.world.level.levelgen.Beardifier;
import com.futureold.worldgen.world.level.levelgen.LegacyRandomSource;
import com.futureold.worldgen.world.level.levelgen.WorldgenRandom;
import com.futureold.worldgen.world.level.levelgen.densityfunction.SamplerContext;
import com.futureold.worldgen.world.level.levelgen.structure.BoundingBox;
import com.futureold.worldgen.world.level.levelgen.structure.Structure;
import com.futureold.worldgen.world.level.levelgen.structure.StructureSet;
import com.futureold.worldgen.world.level.levelgen.structure.StructureSpawnOverride;
import com.futureold.worldgen.world.level.levelgen.structure.StructureStart;
import com.futureold.worldgen.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import com.futureold.worldgen.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import com.futureold.worldgen.world.level.levelgen.structure.placement.StructurePlacement;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The structures of 26.3's overworld that the port has, as its ChunkGenerator's {@code createStructures} (status
 * STRUCTURE_STARTS), {@code createReferences} (STRUCTURE_REFERENCES), the structure part of
 * {@code applyBiomeDecoration} (FEATURES) and {@code findNearestMapStructure} (/locate, the eye of ender).
 * <p>
 * 26.3 keeps a chunk's starts and references in the chunk. Here a start is made again when asked: it is a pure
 * function of the seed and the chunk (Structure.generate seeds its random by them), so nothing is saved, and a start
 * is the same whichever chunk asks for it first. Kept in a bounded cache.
 * <p>
 * A structure set is ported when every structure of it is: {@link #PORTED_SETS}. A new one — its structure classes
 * through port.py, then its set here.
 */
public final class Structures26 implements StructureManager.References {

    /** 26.3's structure sets whose structures are ported (worldgen/structure_set/*), in the order of its registry (by id). */
    public static final List<String> PORTED_SETS = List.of("minecraft:abandoned_camp", "minecraft:ancient_cities",
        "minecraft:buried_treasures", "minecraft:desert_pyramids", "minecraft:end_cities", "minecraft:igloos",
        "minecraft:jungle_temples", "minecraft:mineshafts", "minecraft:nether_complexes", "minecraft:nether_fossils",
        "minecraft:ocean_monuments", "minecraft:ocean_ruins", "minecraft:pillager_outposts",
        "minecraft:ruined_portals", "minecraft:shipwrecks", "minecraft:strongholds", "minecraft:swamp_huts",
        "minecraft:trail_ruins", "minecraft:trial_chambers", "minecraft:villages",
        "minecraft:woodland_mansions");
    /** The structures of those sets (to the mod's advancements: advancement/Structures). */
    public static final List<String> PORTED_STRUCTURES = List.of("minecraft:village_plains", "minecraft:village_desert",
        "minecraft:village_savanna", "minecraft:village_snowy", "minecraft:village_taiga", "minecraft:stronghold",
        "minecraft:trial_chambers", "minecraft:ruined_portal", "minecraft:ruined_portal_desert",
        "minecraft:ruined_portal_jungle", "minecraft:ruined_portal_mountain", "minecraft:ruined_portal_ocean",
        "minecraft:ruined_portal_swamp", "minecraft:ruined_portal_nether", "minecraft:pillager_outpost",
        "minecraft:trail_ruins", "minecraft:abandoned_camp_bamboo_jungle", "minecraft:abandoned_camp_birch_forest",
        "minecraft:abandoned_camp_cherry_grove", "minecraft:abandoned_camp_dappled_forest",
        "minecraft:abandoned_camp_flower_forest", "minecraft:abandoned_camp_forest", "minecraft:abandoned_camp_meadow",
        "minecraft:abandoned_camp_old_growth_birch_forest", "minecraft:abandoned_camp_old_growth_pine_taiga",
        "minecraft:abandoned_camp_old_growth_spruce_taiga", "minecraft:abandoned_camp_pale_garden",
        "minecraft:abandoned_camp_savanna", "minecraft:abandoned_camp_snowy_taiga",
        "minecraft:abandoned_camp_sparse_jungle", "minecraft:abandoned_camp_swamp", "minecraft:abandoned_camp_taiga",
        "minecraft:abandoned_camp_windswept_forest", "minecraft:abandoned_camp_wooded_badlands",
        "minecraft:ancient_city", "minecraft:mineshaft", "minecraft:mineshaft_mesa", "minecraft:desert_pyramid",
        "minecraft:jungle_pyramid", "minecraft:swamp_hut", "minecraft:igloo",
        "minecraft:monument", "minecraft:ocean_ruin_cold", "minecraft:ocean_ruin_warm", "minecraft:shipwreck",
        "minecraft:shipwreck_beached", "minecraft:buried_treasure", "minecraft:mansion", "minecraft:fortress",
        "minecraft:bastion_remnant", "minecraft:nether_fossil", "minecraft:end_city");

    /** STRUCTURE_REFERENCES: the chunks around whose starts are looked at (26.3's range). */
    private static final int REFERENCE_RANGE = 8;
    private static final int MAX_CACHED = 1 << 16;

    /**
     * StrongholdPieces (and other pieces of 26.3) keep their weights in static fields while a start is built: starts
     * are built one at a time.
     */
    private static final Object BUILDING = new Object();

    private final Terrain26 generator;
    private final ChunkGeneratorStructureState state;
    private final LevelHeightAccessor height;
    /** A structure's index in its generation step, as 26.3's registry has it (futureold/structure_steps.json). */
    private final Map<Structure, Integer> stepIndex = new HashMap<>();
    /** The ported structures of each step, in the order of 26.3's registry. */
    private final Map<Integer, List<Structure>> structuresByStep = new HashMap<>();
    private final Map<Structure, String> names = new HashMap<>();
    private final ConcurrentHashMap<Long, List<StructureStart>> starts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, List<StructureStart>> reaching = new ConcurrentHashMap<>();

    public Structures26(Terrain26 generator) {
        this.generator = generator;
        // the level's height, as 26.3's structure context has its chunk's (the Nether's 0…255 over its noise's 0…127)
        this.height = new LevelHeightAccessor() {

            @Override
            public int getHeight() {
                return generator.levelHeight();
            }

            @Override
            public int getMinY() {
                return generator.levelMinY();
            }
        };
        List<Holder<StructureSet>> sets = new ArrayList<>();
        // every dimension's generator has every set, as 26.3's: createForNormal keeps those with a structure whose
        // biomes its biome source has (the Nether's ruined portal and complexes, the End's cities), and a start is
        // tried in its biome only
        for (String id : PORTED_SETS) {
            sets.add(WorldgenRegistries.registry(Registries.STRUCTURE_SET).get(Identifier.parse(id))
                .orElseThrow(() -> new IllegalStateException("No structure set " + id)));
        }
        this.state = ChunkGeneratorStructureState.createForNormal(generator.randomState(), generator.seed(),
            generator.getOrigin(), generator.biomeSource(), sets.stream());
        // 26.3's ServerChunkCache: the ring positions start being found (in the background) with the level
        this.state.ensureStructuresGenerated();
        indexSteps();
    }

    private void indexSteps() {
        Set<Structure> ported = new LinkedHashSet<>();
        for (Holder<StructureSet> set : state.possibleStructureSets()) {
            for (StructureSet.StructureSelectionEntry entry : set.value().structures()) {
                ported.add(entry.structure().value());
                entry.structure().unwrapKey().ifPresent(k -> names.put(entry.structure().value(), k.identifier().toString()));
            }
        }
        JsonObject steps = DataPack.read("futureold", "structure_steps.json").getAsJsonObject();
        Map<String, Structure> byName = new LinkedHashMap<>();
        for (Structure structure : ported) {
            byName.put(names.get(structure), structure);
        }
        for (Map.Entry<String, JsonElement> step : steps.entrySet()) {
            JsonArray ids = step.getValue().getAsJsonArray();
            for (int i = 0; i < ids.size(); i++) {
                Structure structure = byName.get(ids.get(i).getAsString());
                if (structure != null) {
                    stepIndex.put(structure, i);
                }
            }
        }
        for (Structure structure : ported) {
            if (!stepIndex.containsKey(structure)) {
                throw new IllegalStateException("No step index of " + names.get(structure) + ": run tools/worldgen/data.py");
            }
            structuresByStep.computeIfAbsent(structure.step().ordinal(), k -> new ArrayList<>()).add(structure);
        }
        for (List<Structure> list : structuresByStep.values()) {
            list.sort((a, b) -> Integer.compare(stepIndex.get(a), stepIndex.get(b)));
        }
    }

    public ChunkGeneratorStructureState state() {
        return state;
    }

    /** The structure's id (minecraft:stronghold). */
    public String name(Structure structure) {
        return names.get(structure);
    }

    /** The ported structure of the id (minecraft:stronghold), or null. */
    public @Nullable Structure byName(String id) {
        for (Map.Entry<Structure, String> e : names.entrySet()) {
            if (e.getValue().equals(id)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** The ids of a structure tag of 26.3 (tags/worldgen/structure/eye_of_ender_located: minecraft:stronghold). */
    public static Set<String> tag(String name) {
        Set<String> out = new LinkedHashSet<>();
        JsonElement tag = DataPack.read("minecraft", "tags/worldgen/structure/" + name + ".json");
        if (tag != null) {
            for (JsonElement v : tag.getAsJsonObject().getAsJsonArray("values")) {
                String id = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
                if (id.startsWith("#")) {
                    out.addAll(tag(Identifier.parse(id.substring(1)).getPath()));
                } else {
                    out.add(Identifier.parse(id).toString());
                }
            }
        }
        return out;
    }

    /** The world is unloaded: the starts and references found go. */
    void clearCaches() {
        starts.clear();
        reaching.clear();
    }

    // ---- STRUCTURE_STARTS: ChunkGenerator.createStructures ----

    /** The valid starts that begin in the chunk. */
    public List<StructureStart> startsIn(int chunkX, int chunkZ) {
        long key = ChunkPos.pack(chunkX, chunkZ);
        List<StructureStart> found = starts.get(key);
        if (found == null) {
            found = createStructures(new ChunkPos(chunkX, chunkZ));
            if (starts.size() > MAX_CACHED) {
                // the chunks without a start go; a start stays: its pieces keep what placing them learnt, as 26.3
                // keeps them saved in the chunk (a scattered piece's ground height, HPos; which chests are placed), and
                // made again, a pyramid half placed would find another height
                starts.values().removeIf(List::isEmpty);
                if (starts.size() > MAX_CACHED) {
                    starts.clear();
                }
            }
            starts.put(key, found);
        }
        return found;
    }

    private List<StructureStart> createStructures(final ChunkPos sourceChunkPos) {
        List<StructureStart> made = new ArrayList<>(0);
        Climate.Sampler climateSampler = null;
        for (Holder<StructureSet> set : state.possibleStructureSets()) {
            StructurePlacement featurePlacement = set.value().placement();
            List<StructureSet.StructureSelectionEntry> structures = set.value().structures();
            if (!featurePlacement.isStructureChunk(state, sourceChunkPos.x(), sourceChunkPos.z())) {
                continue;
            }
            if (climateSampler == null) {
                climateSampler = state.randomState().createClimateSampler(SamplerContext.builder().enableCaches().build());
            }
            if (structures.size() == 1) {
                tryGenerateStructure(structures.get(0), sourceChunkPos, climateSampler, made);
            } else {
                ArrayList<StructureSet.StructureSelectionEntry> options = new ArrayList<>(structures);
                WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
                random.setLargeFeatureSeed(state.getLevelSeed(), sourceChunkPos.x(), sourceChunkPos.z());
                int total = 0;
                for (StructureSet.StructureSelectionEntry option : options) {
                    total += option.weight();
                }
                while (!options.isEmpty()) {
                    int choice = random.nextInt(total);
                    int index = 0;
                    for (StructureSet.StructureSelectionEntry option : options) {
                        choice -= option.weight();
                        if (choice < 0) {
                            break;
                        }
                        index++;
                    }
                    StructureSet.StructureSelectionEntry selected = options.get(index);
                    if (tryGenerateStructure(selected, sourceChunkPos, climateSampler, made)) {
                        break;
                    }
                    options.remove(index);
                    total -= selected.weight();
                }
            }
        }
        return made.isEmpty() ? List.of() : List.copyOf(made);
    }

    private boolean tryGenerateStructure(StructureSet.StructureSelectionEntry selected, ChunkPos sourceChunkPos,
        Climate.Sampler climateSampler, List<StructureStart> made) {
        Structure structure = selected.structure().value();
        StructureStart start;
        synchronized (BUILDING) {
            start = structure.generate(selected.structure(), generator, generator.biomeSource(), climateSampler,
                state.randomState(), state.getLevelSeed(), sourceChunkPos, height, structure.biomes()::contains);
        }
        if (start != null) {
            made.add(start);
            return true;
        }
        return false;
    }

    /**
     * /place structure's start (PlaceCommand.placeStructure): the structure generated in the chunk as
     * {@link #tryGenerateStructure} does, whatever the biomes there (26.3's {@code b -> true}); null when it does not
     * fit (a pool without a start, a village's height out of range). Not cached: it is not a start of the world.
     */
    public @com.futureold.worldgen.annotations.Nullable StructureStart generateAnywhere(Structure structure, ChunkPos chunkPos) {
        Holder<Structure> holder = WorldgenRegistries.registry(Registries.STRUCTURE).get(Identifier.parse(name(structure)))
            .orElseThrow(() -> new IllegalStateException("No structure " + name(structure)));
        synchronized (BUILDING) {
            return structure.generate(holder, generator, generator.biomeSource(),
                state.randomState().createClimateSampler(SamplerContext.EMPTY_UNCACHED), state.randomState(),
                state.getLevelSeed(), chunkPos, height, b -> true);
        }
    }

    // ---- STRUCTURE_REFERENCES: ChunkGenerator.createReferences ----

    @Override
    public List<StructureStart> startsReaching(int chunkX, int chunkZ) {
        long key = ChunkPos.pack(chunkX, chunkZ);
        List<StructureStart> found = reaching.get(key);
        if (found == null) {
            found = createReferences(chunkX, chunkZ);
            if (reaching.size() > MAX_CACHED) {
                reaching.clear();
            }
            reaching.put(key, found);
        }
        return found;
    }

    private List<StructureStart> createReferences(int targetX, int targetZ) {
        List<StructureStart> found = new ArrayList<>(0);
        int targetBlockX = SectionPos.sectionToBlockCoord(targetX);
        int targetBlockZ = SectionPos.sectionToBlockCoord(targetZ);
        for (int sourceX = targetX - REFERENCE_RANGE; sourceX <= targetX + REFERENCE_RANGE; sourceX++) {
            for (int sourceZ = targetZ - REFERENCE_RANGE; sourceZ <= targetZ + REFERENCE_RANGE; sourceZ++) {
                for (StructureStart start : startsIn(sourceX, sourceZ)) {
                    if (start.getBoundingBox().intersects(targetBlockX, targetBlockZ, targetBlockX + 15, targetBlockZ + 15)) {
                        found.add(start);
                    }
                }
            }
        }
        return found.isEmpty() ? List.of() : List.copyOf(found);
    }

    /** A structure manager over these starts (26.3's, of a region or level). */
    public StructureManager manager() {
        return new StructureManager(this);
    }

    // ---- natural spawning: the structure part of ChunkGenerator.getMobsAt ----

    /**
     * The spawn override of the category at the position (StructureSpawnOverride: the structure's own mobs, none in a
     * trial chamber's pieces), or null where no structure overrides it (the biome's mobs). 26.3's getMobsAt over the
     * starts reaching the chunk (its references).
     */
    public @Nullable StructureSpawnOverride spawnOverrideAt(MobCategory category, int x, int y, int z) {
        List<StructureStart> found = startsReaching(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
        if (found.isEmpty()) {
            return null;
        }
        StructureManager structureManager = null;
        for (StructureStart start : found) {
            StructureSpawnOverride override = start.getStructure().spawnOverrides().get(category);
            if (override == null) {
                continue;
            }
            if (override.boundingBox() == StructureSpawnOverride.BoundingBoxType.PIECE) {
                if (structureManager == null) {
                    structureManager = manager();
                }
                if (structureManager.structureHasPieceAt(x, y, z, start)) {
                    return override;
                }
            } else if (start.getBoundingBox().isInside(x, y, z)) {
                return override;
            }
        }
        return null;
    }

    // ---- NOISE: NoiseBasedChunkGenerator.doFill's Beardifier ----

    public Beardifier beardifier(ChunkPos chunkPos) {
        return Beardifier.forStructuresInChunk(manager(), chunkPos);
    }

    // ---- FEATURES: the structures of ChunkGenerator.applyBiomeDecoration's step ----

    /** The structures of the step placed in the chunk, before the step's features (26.3's order and seeds). */
    public void placeStep(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager, WorldgenRandom random,
        long decorationSeed, int step) {
        List<Structure> structures = structuresByStep.get(step);
        if (structures == null) {
            return;
        }
        ChunkPos centerPos = chunk.getPos();
        for (Structure structure : structures) {
            random.setFeatureSeed(decorationSeed, stepIndex.get(structure), step);
            for (StructureStart start : structureManager.startsForStructure(centerPos.x(), centerPos.z(), structure)) {
                try {
                    start.placeInChunk(level, structureManager, generator, random, getWritableArea(chunk), centerPos);
                } catch (RuntimeException e) {
                    // 26.3 crashes the game here; the port logs the structure it cannot place yet, once
                    FeatureErrors.report("structure", name(structure), e);
                }
            }
        }
    }

    private static BoundingBox getWritableArea(final ChunkAccess chunk) {
        ChunkPos chunkPos = chunk.getPos();
        int targetBlockX = chunkPos.getMinBlockX();
        int targetBlockZ = chunkPos.getMinBlockZ();
        LevelHeightAccessor heightAccessor = chunk.getHeightAccessorForGeneration();
        int minY = heightAccessor.getMinY() + 1;
        int maxY = heightAccessor.getMaxY();
        return new BoundingBox(targetBlockX, minY, targetBlockZ, targetBlockX + 15, maxY, targetBlockZ + 15);
    }

    // ---- ChunkGenerator.findNearestMapStructure ----

    /** The nearest of these structures (26.3's ids) to the position: its locate position and id, or null. */
    public @Nullable Pair<BlockPos, String> findNearestMapStructure(Set<String> wanted, BlockPos pos, int maxSearchRadius) {
        return findNearestMapStructure(wanted, pos, maxSearchRadius, null);
    }

    /**
     * findNearestMapStructure with skipKnownStructures (an explorer map's): 26.3 skips a start that cannot be
     * referenced any more (tryAddReference: one map each). Starts are not kept here, so the starts already referenced
     * are those {@code known} tests (its locate position and id; item/ExplorerMaps keeps them), null for none (/locate,
     * the eye of ender); the caller adds the one found.
     */
    public @Nullable Pair<BlockPos, String> findNearestMapStructure(Set<String> wanted, BlockPos pos, int maxSearchRadius,
        java.util.function.@Nullable BiPredicate<BlockPos, String> known) {
        Map<StructurePlacement, Set<Structure>> placementScans = new LinkedHashMap<>();
        for (Holder<StructureSet> set : state.possibleStructureSets()) {
            for (StructureSet.StructureSelectionEntry entry : set.value().structures()) {
                Structure structure = entry.structure().value();
                if (wanted.contains(name(structure))) {
                    for (StructurePlacement placement : state.getPlacementsForStructure(entry.structure())) {
                        placementScans.computeIfAbsent(placement, p -> new LinkedHashSet<>()).add(structure);
                    }
                }
            }
        }
        if (placementScans.isEmpty()) {
            return null;
        }

        Pair<BlockPos, String> nearest = null;
        double distanceSqr = Double.MAX_VALUE;
        List<Map.Entry<StructurePlacement, Set<Structure>>> randomSpreadEntries = new ArrayList<>(placementScans.size());
        for (Map.Entry<StructurePlacement, Set<Structure>> entry : placementScans.entrySet()) {
            StructurePlacement placement = entry.getKey();
            if (placement instanceof ConcentricRingsStructurePlacement rings) {
                Pair<BlockPos, String> generating = getNearestGeneratedStructure(entry.getValue(), pos, known, rings);
                if (generating != null) {
                    double newDistanceSqr = pos.distSqr(generating.getFirst());
                    if (newDistanceSqr < distanceSqr) {
                        distanceSqr = newDistanceSqr;
                        nearest = generating;
                    }
                }
            } else if (placement instanceof RandomSpreadStructurePlacement) {
                randomSpreadEntries.add(entry);
            }
        }

        if (!randomSpreadEntries.isEmpty()) {
            int chunkOriginX = SectionPos.blockToSectionCoord(pos.getX());
            int chunkOriginZ = SectionPos.blockToSectionCoord(pos.getZ());
            for (int radius = 0; radius <= maxSearchRadius; radius++) {
                boolean foundSomething = false;
                for (Map.Entry<StructurePlacement, Set<Structure>> entry : randomSpreadEntries) {
                    Pair<BlockPos, String> structurePos = getNearestGeneratedStructure(entry.getValue(), chunkOriginX,
                        chunkOriginZ, radius, known, state.getLevelSeed(), (RandomSpreadStructurePlacement) entry.getKey());
                    if (structurePos != null) {
                        foundSomething = true;
                        double newDistanceSqr = pos.distSqr(structurePos.getFirst());
                        if (newDistanceSqr < distanceSqr) {
                            distanceSqr = newDistanceSqr;
                            nearest = structurePos;
                        }
                    }
                }
                if (foundSomething) {
                    return nearest;
                }
            }
        }
        return nearest;
    }

    private @Nullable Pair<BlockPos, String> getNearestGeneratedStructure(Set<Structure> structures, BlockPos pos,
        java.util.function.@Nullable BiPredicate<BlockPos, String> known, ConcentricRingsStructurePlacement rings) {
        List<ChunkPos> positions = state.getRingPositionsFor(rings);
        if (positions == null) {
            throw new IllegalStateException("Somehow tried to find structures for a placement that doesn't exist");
        }
        Pair<BlockPos, String> closestPos = null;
        double closest = Double.MAX_VALUE;
        for (ChunkPos chunkPos : positions) {
            BlockPos structurePos = new BlockPos(SectionPos.sectionToBlockCoord(chunkPos.x(), 8), 32,
                SectionPos.sectionToBlockCoord(chunkPos.z(), 8));
            double distSqr = structurePos.distSqr(pos);
            if (closestPos == null || distSqr < closest) {
                Pair<BlockPos, String> generating = getStructureGeneratingAt(structures, known, rings, chunkPos);
                if (generating != null) {
                    closestPos = generating;
                    closest = distSqr;
                }
            }
        }
        return closestPos;
    }

    private @Nullable Pair<BlockPos, String> getNearestGeneratedStructure(Set<Structure> structures, int chunkOriginX,
        int chunkOriginZ, int radius, java.util.function.@Nullable BiPredicate<BlockPos, String> known, long seed,
        RandomSpreadStructurePlacement config) {
        int spacing = config.spacing();
        for (int x = -radius; x <= radius; x++) {
            boolean xEdge = x == -radius || x == radius;
            for (int z = -radius; z <= radius; z++) {
                boolean zEdge = z == -radius || z == radius;
                if (xEdge || zEdge) {
                    int sectorX = chunkOriginX + spacing * x;
                    int sectorZ = chunkOriginZ + spacing * z;
                    ChunkPos chunkTarget = config.getPotentialStructureChunk(seed, sectorX, sectorZ);
                    Pair<BlockPos, String> generating = getStructureGeneratingAt(structures, known, config, chunkTarget);
                    if (generating != null) {
                        return generating;
                    }
                }
            }
        }
        return null;
    }

    // 26.3 asks its StructureCheck first; the start itself says the same. skipKnownStructures: a start already
    // referenced is passed over (tryAddReference), the next structure of the chunk looked at
    private @Nullable Pair<BlockPos, String> getStructureGeneratingAt(Set<Structure> structures,
        java.util.function.@Nullable BiPredicate<BlockPos, String> known, StructurePlacement config, ChunkPos chunkTarget) {
        for (StructureStart start : startsIn(chunkTarget.x(), chunkTarget.z())) {
            if (structures.contains(start.getStructure())) {
                BlockPos locatePos = config.getLocatePos(start.getChunkPos());
                String id = name(start.getStructure());
                if (known == null || !known.test(locatePos, id)) {
                    return Pair.of(locatePos, id);
                }
            }
        }
        return null;
    }
}
