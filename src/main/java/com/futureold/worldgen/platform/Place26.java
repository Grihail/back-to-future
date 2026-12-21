package com.futureold.worldgen.platform;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.minecraft.command.CommandException;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.core.SectionPos;
import com.futureold.worldgen.core.registries.Registries;
import com.futureold.worldgen.resources.Identifier;
import com.futureold.worldgen.util.RandomSource;
import com.futureold.worldgen.world.level.ChunkPos;
import com.futureold.worldgen.world.level.StructureManager;
import com.futureold.worldgen.world.level.block.Mirror;
import com.futureold.worldgen.world.level.block.Rotation;
import com.futureold.worldgen.world.level.levelgen.densityfunction.SamplerContext;
import com.futureold.worldgen.world.level.levelgen.feature.Feature;
import com.futureold.worldgen.world.level.levelgen.structure.BoundingBox;
import com.futureold.worldgen.world.level.levelgen.structure.PoolElementStructurePiece;
import com.futureold.worldgen.world.level.levelgen.structure.Structure;
import com.futureold.worldgen.world.level.levelgen.structure.StructurePiece;
import com.futureold.worldgen.world.level.levelgen.structure.StructureStart;
import com.futureold.worldgen.world.level.levelgen.structure.pools.JigsawPlacement;
import com.futureold.worldgen.world.level.levelgen.structure.pools.StructureTemplatePool;
import com.futureold.worldgen.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import com.futureold.worldgen.world.level.levelgen.structure.structures.JigsawStructure;
import com.futureold.worldgen.world.level.levelgen.structure.templatesystem.BlockRotProcessor;
import com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureTemplate;
import com.futureold.worldgen.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Generation side of /place: features, jigsaws, structures and templates in a live world. */
public final class Place26 {

    private static final Logger LOG = LogManager.getLogger("futureold-worldgen");

    private Place26() {}

    // ---- what there is (with the namespace: minecraft:village/plains/houses) ----

    private static List<String> features;

    /** The features of 26.3's data whose type the port has (read once: one that does not decode is left out). */
    public static synchronized List<String> features() {
        if (features == null) {
            List<String> out = new ArrayList<>();
            for (String id : ids(DataPack.list("minecraft", "worldgen/feature", ".json"))) {
                try {
                    WorldgenRegistries.registry(Registries.FEATURE).get(Identifier.parse(id)).orElseThrow().value();
                    out.add(id);
                } catch (RuntimeException e) {
                    LOG.debug("/place: no feature {}: {}", id, e.getMessage());
                }
            }
            features = Collections.unmodifiableList(out);
        }
        return features;
    }

    /** The template pools whose templates the mod has (their folder's: village/, trial_chambers/), and the empty one. */
    public static List<String> pools() {
        Set<String> folders = new LinkedHashSet<>();
        for (String t : DataPack.list("minecraft", "structure", ".nbt")) {
            folders.add(t.substring(0, t.indexOf('/') + 1));
        }
        List<String> out = new ArrayList<>();
        for (String p : DataPack.list("minecraft", "worldgen/template_pool", ".json")) {
            if (p.equals("empty") || folders.contains(p.substring(0, p.indexOf('/') + 1))) {
                out.add("minecraft:" + p);
            }
        }
        return out;
    }

    public static List<String> structures() {
        return Structures26.PORTED_STRUCTURES;
    }

    public static List<String> templates() {
        return ids(DataPack.list("minecraft", "structure", ".nbt"));
    }

    private static List<String> ids(List<String> paths) {
        List<String> out = new ArrayList<>(paths.size());
        for (String p : paths) {
            out.add("minecraft:" + p);
        }
        return Collections.unmodifiableList(out);
    }

    // ---- PlaceCommand ----

    /** PlaceCommand.placeFeature; the feature's id (minecraft:oak). */
    public static void feature(World world, String id, int x, int y, int z) {
        Terrain26 terrain = generator(world);
        Identifier key = Identifier.tryParse(id);
        if (key == null || !features().contains(key.toString())) {
            throw new CommandException("argument.resource_or_id.no_such_element", id, Registries.FEATURE.identifier().toString());
        }
        Feature feature = WorldgenRegistries.registry(Registries.FEATURE).get(key).orElseThrow().value();
        BlockPos pos = new BlockPos(x, y, z);
        ChunkPos chunkPos = ChunkPos.containing(pos);
        checkLoaded(world, chunkPos.x() - 1, chunkPos.z() - 1, chunkPos.x() + 1, chunkPos.z() + 1);
        LiveLevel26 level = new LiveLevel26(world, terrain, y);
        boolean placed;
        try {
            placed = feature.place(level, terrain, level.getRandom(), pos);
        } catch (RuntimeException e) {
            // 26.3 would crash; nothing goes into the world
            LOG.error("/place feature {} at {} failed", key, pos, e);
            throw new CommandException("commands.place.feature.failed");
        }
        level.commit();
        if (!placed) {
            throw new CommandException("commands.place.feature.failed");
        }
    }

    /** PlaceCommand.placeJigsaw (JigsawPlacement.generateJigsaw). */
    public static void jigsaw(World world, String poolId, String target, int maxDepth, int x, int y, int z) {
        Terrain26 terrain = generator(world);
        Identifier poolKey = Identifier.tryParse(poolId);
        if (poolKey == null || !pools().contains(poolKey.toString())) {
            throw new CommandException("commands.place.jigsaw.invalid", poolId);
        }
        Identifier targetKey = Identifier.tryParse(target);
        if (targetKey == null) {
            throw new CommandException("argument.id.invalid");
        }
        BlockPos pos = new BlockPos(x, y, z);
        ChunkPos chunk = ChunkPos.containing(pos);
        checkLoaded(world, chunk.x(), chunk.z(), chunk.x(), chunk.z());
        Holder<StructureTemplatePool> pool = WorldgenRegistries.registry(Registries.TEMPLATE_POOL).get(poolKey).orElseThrow();
        LiveLevel26 level = new LiveLevel26(world, terrain, y);
        try {
            Structure.GenerationContext generationContext = new Structure.GenerationContext(terrain, terrain.biomeSource(),
                terrain.randomState().createClimateSampler(SamplerContext.EMPTY_UNCACHED), terrain.randomState(), terrain.seed(),
                chunk, level, b -> true);
            Optional<Structure.GenerationStub> stub = JigsawPlacement.addPieces(generationContext, pool, Optional.of(targetKey), maxDepth,
                pos, false, Optional.empty(), new JigsawStructure.MaxDistance(128), PoolAliasLookup.EMPTY,
                JigsawStructure.DEFAULT_DIMENSION_PADDING, JigsawStructure.DEFAULT_LIQUID_SETTINGS);
            if (stub.isEmpty()) {
                throw new CommandException("commands.place.jigsaw.failed");
            }
            StructureManager structureManager = terrain.structures().manager();
            for (StructurePiece piece : stub.get().getPiecesBuilder().build().pieces()) {
                if (piece instanceof PoolElementStructurePiece poolPiece) {
                    poolPiece.place(level, structureManager, terrain, level.getRandom(), BoundingBox.infinite(), pos, false);
                }
            }
        } catch (RuntimeException e) {
            if (e instanceof CommandException) {
                throw e;
            }
            LOG.error("/place jigsaw {} {} at {} failed", poolKey, targetKey, pos, e);
            throw new CommandException("commands.place.jigsaw.failed");
        }
        level.commit();
    }

    /** PlaceCommand.placeStructure; the structure's id (minecraft:trial_chambers). */
    public static void structure(World world, String id, int x, int y, int z) {
        Terrain26 terrain = generator(world);
        Identifier key = Identifier.tryParse(id);
        Structure structure = key == null ? null : terrain.structures().byName(key.toString());
        if (structure == null) {
            throw new CommandException("commands.place.structure.invalid", id);
        }
        StructureStart start;
        try {
            start = terrain.structures().generateAnywhere(structure, ChunkPos.containing(new BlockPos(x, y, z)));
        } catch (RuntimeException e) {
            LOG.error("/place structure {} at {}, {}, {} failed", key, x, y, z, e);
            throw new CommandException("commands.place.structure.failed");
        }
        if (start == null) {
            throw new CommandException("commands.place.structure.failed");
        }
        BoundingBox box = start.getBoundingBox();
        int minX = SectionPos.blockToSectionCoord(box.minX()), minZ = SectionPos.blockToSectionCoord(box.minZ());
        int maxX = SectionPos.blockToSectionCoord(box.maxX()), maxZ = SectionPos.blockToSectionCoord(box.maxZ());
        checkLoaded(world, minX, minZ, maxX, maxZ);
        LiveLevel26 level = new LiveLevel26(world, terrain, y);
        StructureManager structureManager = terrain.structures().manager();
        try {
            for (int cx = minX; cx <= maxX; cx++) {
                for (int cz = minZ; cz <= maxZ; cz++) {
                    ChunkPos c = new ChunkPos(cx, cz);
                    start.placeInChunk(level, structureManager, terrain, level.getRandom(), new BoundingBox(c.getMinBlockX(),
                        level.getMinY(), c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxY() + 1, c.getMaxBlockZ()), c);
                }
            }
        } catch (RuntimeException e) {
            LOG.error("/place structure {} at {}, {}, {} failed", key, x, y, z, e);
            throw new CommandException("commands.place.structure.failed");
        }
        level.commit();
    }

    /** PlaceCommand.placeTemplate; rotation and mirror by 26.3's names (none, clockwise_90, left_right...). */
    public static void template(World world, String id, int x, int y, int z, String rotation, String mirror, float integrity,
        int seed, boolean strict) {
        Identifier key = Identifier.tryParse(id);
        Optional<StructureTemplate> maybe = key == null || !templates().contains(key.toString()) ? Optional.empty()
            : StructureTemplateManager.INSTANCE.get(key);
        if (maybe.isEmpty()) {
            throw new CommandException("commands.place.template.invalid", id);
        }
        StructureTemplate template = maybe.get();
        BlockPos pos = new BlockPos(x, y, z);
        ChunkPos from = ChunkPos.containing(pos);
        ChunkPos to = ChunkPos.containing(pos.offset(template.getSize()));
        checkLoaded(world, from.x(), from.z(), to.x(), to.z());
        StructurePlaceSettings placeSettings = new StructurePlaceSettings().setMirror(mirror(mirror)).setRotation(rotation(rotation))
            .setKnownShape(strict);
        if (integrity < 1.0F) {
            placeSettings.clearProcessors().addProcessor(new BlockRotProcessor(integrity)).setRandom(createRandom(seed));
        }
        LiveLevel26 level = new LiveLevel26(world, Locate26.terrain(world), y);
        boolean placed;
        try {
            placed = template.placeInWorld(level, pos, pos, placeSettings, createRandom(seed), 2 | (strict ? 816 : 0));
        } catch (RuntimeException e) {
            LOG.error("/place template {} at {} failed", key, pos, e);
            throw new CommandException("commands.place.template.failed");
        }
        if (!placed) {
            throw new CommandException("commands.place.template.failed");
        }
        level.commit();
    }

    /** 26.3's names of the rotations and the mirrors (TemplateRotationArgument, TemplateMirrorArgument). */
    public static List<String> rotations() {
        List<String> out = new ArrayList<>();
        for (Rotation r : Rotation.values()) {
            out.add(r.getSerializedName());
        }
        return out;
    }

    public static List<String> mirrors() {
        List<String> out = new ArrayList<>();
        for (Mirror m : Mirror.values()) {
            out.add(m.getSerializedName());
        }
        return out;
    }

    private static Rotation rotation(String name) {
        for (Rotation r : Rotation.values()) {
            if (r.getSerializedName().equals(name)) {
                return r;
            }
        }
        throw new CommandException("argument.enum.invalid", name);
    }

    private static Mirror mirror(String name) {
        for (Mirror m : Mirror.values()) {
            if (m.getSerializedName().equals(name)) {
                return m;
            }
        }
        throw new CommandException("argument.enum.invalid", name);
    }

    /** StructureBlockEntity.createRandom: the seed's, or the clock's for 0. */
    private static RandomSource createRandom(long seed) {
        return seed == 0L ? RandomSource.create(System.currentTimeMillis()) : RandomSource.create(seed);
    }

    /** The world's 26.3 generator, or the mod's error: feature, jigsaw and structure are its. */
    private static Terrain26 generator(World world) {
        Terrain26 terrain = Locate26.terrain(world);
        if (terrain == null) {
            throw new CommandException("futureold.commands.place.no_generator",
                new ChatComponentTranslation("generator." + (WorldTypes26.full != null ? WorldTypes26.FULL_NAME : WorldTypes26.LOW_NAME)));
        }
        return terrain;
    }

    /** PlaceCommand.checkLoaded: every chunk of the rectangle loaded, or BlockPosArgument.ERROR_NOT_LOADED. */
    private static void checkLoaded(World world, int minX, int minZ, int maxX, int maxZ) {
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (!world.getChunkProvider().chunkExists(cx, cz)) {
                    throw new CommandException("argument.pos.unloaded");
                }
            }
        }
    }
}
