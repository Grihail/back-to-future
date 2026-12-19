package com.futureold.worldgen.platform;

import java.util.Set;

import net.minecraft.world.World;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Holder;
import com.futureold.worldgen.datafixers.util.Pair;
import com.futureold.worldgen.world.level.LevelReader;
import com.futureold.worldgen.world.level.biome.Biome;
import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.chunk.ChunkAccess;
import com.futureold.worldgen.world.level.levelgen.Heightmap;
import com.futureold.worldgen.world.level.material.FluidState;

/**
 * /locate in a world "Default (26.3)" (command/LocateCommand): its biomes are 26.3's biome source's (its 1.7.10 columns
 * and points are the same, LegacyBiome and Biomes3D), found as ServerLevel.findClosestBiome3d (BiomeSource.findClosestBiome3d over the level's height).
 */
public final class Locate26 {

    private Locate26() {}

    /** The generator of 26.3 of the world, or null (another world type, or the client). */
    public static Terrain26 terrain(World world) {
        ChunkProvider26 provider = ChunkProvider26.of(world);
        return provider == null ? null : provider.decorations().terrain();
    }

    /**
     * The ported structures of 26.3 to the mod's commands and advancements (pre-init): /locate
     * structure (command/StructureLocators: Structures26.findNearestMapStructure, the rings and the random spread at
     * once) and a structure at a block (advancement/Structures: StructureManager.getStructureWithPieceAt).
     */
    public static void registerStructures() {
        com.futureold.command.StructureLocators.register(new com.futureold.command.StructureLocators.Locator() {

            @Override
            public java.util.List<com.futureold.command.StructureLocators.Found> ring(World world, Set<String> wanted,
                int chunkX, int chunkZ, int radius) {
                return ring(world, wanted, chunkX, chunkZ, radius, com.futureold.command.StructureLocators.MAX_RADIUS, null);
            }

            /** All rings at once (radius 0): findNearestMapStructure, skipKnownStructures as {@code skip} tests. */
            @Override
            public java.util.List<com.futureold.command.StructureLocators.Found> ring(World world, Set<String> wanted,
                int chunkX, int chunkZ, int radius, int maxRadius,
                java.util.function.Predicate<com.futureold.command.StructureLocators.Found> skip) {
                Terrain26 terrain = terrain(world);
                if (terrain == null || radius != 0) {
                    return null;
                }
                Set<String> ids = new java.util.HashSet<>();
                for (String w : wanted) {
                    ids.add("minecraft:" + w);
                }
                Pair<BlockPos, String> found = terrain.structures().findNearestMapStructure(ids,
                    new BlockPos((chunkX << 4) + 8, 0, (chunkZ << 4) + 8), maxRadius,
                    skip == null ? null
                        : (pos, id) -> skip.test(new com.futureold.command.StructureLocators.Found(pos.getX(), pos.getZ(), strip(id))));
                return found == null ? null
                    : java.util.List.of(new com.futureold.command.StructureLocators.Found(found.getFirst().getX(),
                        found.getFirst().getZ(), strip(found.getSecond())));
            }
        });
        for (String id : Structures26.PORTED_STRUCTURES) {
            com.futureold.advancement.Structures.register(strip(id), (world, x, y, z) -> {
                Terrain26 terrain = terrain(world);
                if (terrain == null) {
                    return false;
                }
                com.futureold.worldgen.world.level.levelgen.structure.Structure structure = terrain.structures().byName(id);
                // the world's y, the structures' 26.3's (com.futureold.compat.Height.shift)
                return structure != null && terrain.structures().manager()
                    .getStructureWithPieceAt(x, com.futureold.compat.Height.to26(world, y), z, structure) != null;
            });
        }
    }

    /**
     * The eye of ender's structure (ChunkProvider26.func_147416_a, 1.7.10's "Stronghold"): EnderEyeItem's
     * findNearestMapStructure of the tag eye_of_ender_located, 100 cells about the thrower; null if none.
     */
    public static BlockPos eyeOfEnder(Terrain26 terrain, int x, int y, int z) {
        Pair<BlockPos, String> found = terrain.structures().findNearestMapStructure(Structures26.tag("eye_of_ender_located"),
            new BlockPos(x, y, z), 100);
        return found == null ? null : found.getFirst();
    }

    /** Whether the world's generator is 26.3's. */
    public static boolean is26(World world) {
        return terrain(world) != null;
    }

    /**
     * ServerLevel.findClosestBiome3d: the nearest biome of these names (26.3's, without the namespace): {x, y, z, its
     * registered name}, or null; the world's y in and out (the search's is 26.3's: com.futureold.compat.Height.shift).
     */
    public static Object[] findClosestBiome3d(World world, Set<String> names, int x, int y, int z, int radius,
        int horizontalStep, int verticalStep) {
        Terrain26 terrain = terrain(world);
        if (terrain == null) {
            return null;
        }
        int shift = com.futureold.compat.Height.shift(world);
        Pair<BlockPos, Holder<Biome>> found = terrain.biomeSource().findClosestBiome3d(
            new BlockPos(x, y - shift, z), radius, horizontalStep, verticalStep,
            b -> names.contains(strip(b.getRegisteredName())), terrain.randomState(), new Height(terrain));
        if (found == null) {
            return null;
        }
        BlockPos p = found.getFirst();
        return new Object[] { p.getX(), p.getY() + shift, p.getZ(), found.getSecond().getRegisteredName() };
    }

    /** The level's height for a search over the biome source (findClosestBiome3d). */
    public static LevelReader height(Terrain26 terrain) {
        return new Height(terrain);
    }

    private static String strip(String id) {
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(i + 1);
    }

    /** The level's height, all findClosestBiome3d reads of it (its min_y and max_y). */
    private static final class Height implements LevelReader {

        private final Terrain26 terrain;

        Height(Terrain26 terrain) {
            this.terrain = terrain;
        }

        @Override
        public int getMinY() {
            return terrain.getMinY();
        }

        @Override
        public int getHeight() {
            return terrain.getGenDepth();
        }

        @Override
        public ChunkAccess getChunk(int chunkX, int chunkZ) {
            return null;
        }

        @Override
        public boolean hasChunk(int chunkX, int chunkZ) {
            return false;
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            return getMinY();
        }

        @Override
        public Holder<Biome> getBiome(BlockPos pos) {
            return terrain.biomeAt(pos.getX(), pos.getY(), pos.getZ());
        }

        @Override
        public int getSeaLevel() {
            return terrain.getSeaLevel();
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return Blocks.VOID_AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }
    }
}
