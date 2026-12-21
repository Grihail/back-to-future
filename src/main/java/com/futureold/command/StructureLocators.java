package com.futureold.command;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.gen.structure.MapGenMineshaft;
import net.minecraft.world.gen.structure.MapGenNetherBridge;
import net.minecraft.world.gen.structure.MapGenScatteredFeature;
import net.minecraft.world.gen.structure.MapGenStronghold;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.MapGenVillage;

import com.futureold.advancement.Biomes26;
import com.futureold.mixins.early.AccessorMapGenBase;
import com.futureold.mixins.early.AccessorMapGenScatteredFeature;
import com.futureold.mixins.early.AccessorMapGenStronghold;
import com.futureold.mixins.early.AccessorMapGenStructure;
import com.futureold.mixins.early.AccessorMapGenVillage;

/** Where a world's generators would start structures, for /locate structure. */
public final class StructureLocators {

    /** A structure that would start: its locate position (26.3's StructurePlacement.getLocatePos: x, z) and 26.3 id. */
    public static final class Found {

        public final int x;
        public final int z;
        public final String id;

        public Found(int x, int z, String id) {
            this.x = x;
            this.z = z;
            this.id = id;
        }
    }

    /** The structures of a world's generator, by 26.3's ids (without the namespace). */
    public interface Locator {

        /** The wanted structures on ring {@code radius} of placement cells around a chunk, or null. */
        List<Found> ring(World world, Set<String> wanted, int chunkX, int chunkZ, int radius);

        /** {@link #ring} that leaves out what {@code skip} tests, for a search of {@code maxRadius} rings. */
        default List<Found> ring(World world, Set<String> wanted, int chunkX, int chunkZ, int radius, int maxRadius,
            java.util.function.Predicate<Found> skip) {
            return ring(world, wanted, chunkX, chunkZ, radius);
        }

        /** All structures of the wanted ids placed at once (26.3's concentric rings: strongholds), or null. */
        default List<Found> all(World world, Set<String> wanted) {
            return null;
        }
    }

    /** 26.3's MAX_STRUCTURE_SEARCH_RADIUS. */
    public static final int MAX_RADIUS = 100;

    private static final List<Locator> LOCATORS = new CopyOnWriteArrayList<>(
        Collections.<Locator>singletonList(new MapGens()));

    private StructureLocators() {}

    /** Another generator's structures (asked after the 1.7.10 generators of the world). */
    public static void register(Locator locator) {
        LOCATORS.add(locator);
    }

    /** The nearest of the wanted structures to a block (x, z), or null: 26.3's findNearestMapStructure. */
    public static Found nearest(World world, Set<String> wanted, int x, int z) {
        return nearest(world, wanted, x, z, MAX_RADIUS, null);
    }

    /** The nearest wanted structure within {@code radius} rings, or null; {@code skip} leaves some out. */
    public static Found nearest(World world, Set<String> wanted, int x, int z, int radius,
        java.util.function.Predicate<Found> skip) {
        if (!world.getWorldInfo().isMapFeaturesEnabled()) {
            // 26.3: no structures when the world does not generate them
            return null;
        }
        Found best = null;
        long bestDist = Long.MAX_VALUE;
        for (Locator l : LOCATORS) {
            List<Found> all = l.all(world, wanted);
            if (all != null) {
                for (Found f : all) {
                    if (skip != null && skip.test(f)) {
                        continue;
                    }
                    long d = dist(f, x, z);
                    if (d < bestDist) {
                        best = f;
                        bestDist = d;
                    }
                }
            }
        }
        int cx = x >> 4, cz = z >> 4;
        for (int r = 0; r <= Math.min(radius, MAX_RADIUS); r++) {
            boolean any = false;
            for (Locator l : LOCATORS) {
                List<Found> ring = l.ring(world, wanted, cx, cz, r, Math.min(radius, MAX_RADIUS), skip);
                if (ring == null) {
                    continue;
                }
                for (Found f : ring) {
                    if (skip != null && skip.test(f)) {
                        continue;
                    }
                    any = true;
                    long d = dist(f, x, z);
                    if (d < bestDist) {
                        best = f;
                        bestDist = d;
                    }
                }
            }
            if (any) {
                return best;
            }
        }
        return best;
    }

    private static long dist(Found f, int x, int z) {
        long dx = f.x - x, dz = f.z - z;
        return dx * dx + dz * dz;
    }

    /** The cells on a ring about one (its edge; the cell itself at 0), as {x, z}. */
    static List<int[]> ringCells(int cx, int cz, int r) {
        List<int[]> out = new ArrayList<>(Math.max(1, 8 * r));
        for (int x = -r; x <= r; x++) {
            boolean xEdge = x == -r || x == r;
            for (int z = -r; z <= r; z++) {
                if (xEdge || z == -r || z == r) {
                    out.add(new int[] { cx + x, cz + z });
                }
            }
        }
        return out;
    }

    // ---- the world's 1.7.10 generators ----

    /** 26.3's villages, by their biomes (has_structure/village_*): the first whose biomes hold the village's. */
    private static final List<String> VILLAGES = Arrays
        .asList("village_desert", "village_savanna", "village_snowy", "village_taiga", "village_plains");
    private static final List<String> TEMPLES = Arrays.asList("desert_pyramid", "jungle_pyramid", "swamp_hut");
    private static final List<String> MINESHAFTS = Arrays.asList("mineshaft", "mineshaft_mesa");

    /** The MapGenStructure generators of the world's chunk provider. */
    static final class MapGens implements Locator {

        private final Map<IChunkProvider, List<MapGenStructure>> byProvider = new WeakHashMap<>();

        List<MapGenStructure> generators(World world) {
            if (!(world instanceof WorldServer)) {
                return Collections.emptyList();
            }
            ChunkProviderServer server = ((WorldServer) world).theChunkProviderServer;
            IChunkProvider p = server == null ? null : server.currentChunkProvider;
            if (p == null) {
                return Collections.emptyList();
            }
            List<MapGenStructure> gens = byProvider.get(p);
            if (gens == null) {
                Set<MapGenStructure> found = new LinkedHashSet<>();
                for (Class<?> c = p.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                    for (Field f : c.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers())) {
                            continue;
                        }
                        try {
                            f.setAccessible(true);
                            Object v = f.get(p);
                            if (v instanceof MapGenStructure) {
                                found.add((MapGenStructure) v);
                            } else if (v instanceof Collection) {
                                for (Object o : (Collection<?>) v) {
                                    if (o instanceof MapGenStructure) {
                                        found.add((MapGenStructure) o);
                                    }
                                }
                            }
                        } catch (Exception | LinkageError e) {
                            // a field it does not let read: not a generator of structures
                        }
                    }
                }
                gens = new ArrayList<>(found);
                byProvider.put(p, gens);
            }
            for (MapGenStructure g : gens) {
                // a generator that has not generated yet in this session does not know its world
                if (((AccessorMapGenBase) g).futureold$world() == null) {
                    ((AccessorMapGenBase) g).futureold$setWorld(world);
                }
            }
            return gens;
        }

        @Override
        public List<Found> all(World world, Set<String> wanted) {
            if (!wanted.contains("stronghold")) {
                return null;
            }
            List<Found> out = new ArrayList<>();
            for (MapGenStructure g : generators(world)) {
                if (g instanceof MapGenStronghold) {
                    // its rings are placed on the first test (MapGenStronghold.canSpawnStructureAtCoords)
                    ((AccessorMapGenStructure) g).futureold$canSpawnAt(0, 0);
                    ChunkCoordIntPair[] coords = ((AccessorMapGenStronghold) g).futureold$coords();
                    if (coords != null) {
                        for (ChunkCoordIntPair c : coords) {
                            if (c != null) {
                                out.add(found(c.chunkXPos, c.chunkZPos, "stronghold"));
                            }
                        }
                    }
                }
            }
            return out;
        }

        @Override
        public List<Found> ring(World world, Set<String> wanted, int chunkX, int chunkZ, int radius) {
            List<Found> out = null;
            for (MapGenStructure g : generators(world)) {
                List<Found> found;
                if (g instanceof MapGenVillage) {
                    found = villages(world, (MapGenVillage) g, wanted, chunkX, chunkZ, radius);
                } else if (g instanceof MapGenScatteredFeature) {
                    found = temples(world, (MapGenScatteredFeature) g, wanted, chunkX, chunkZ, radius);
                } else if (g instanceof MapGenMineshaft) {
                    found = mineshafts(world, g, wanted, chunkX, chunkZ, radius);
                } else if (g instanceof MapGenNetherBridge) {
                    found = fortresses(world, g, wanted, chunkX, chunkZ, radius);
                } else {
                    continue;
                }
                if (found != null && !found.isEmpty()) {
                    if (out == null) {
                        out = new ArrayList<>();
                    }
                    out.addAll(found);
                }
            }
            return out;
        }

        /** MapGenVillage: one chance a cell (World.setRandomSeed with its salt), the generator tests the biomes. */
        private static List<Found> villages(World world, MapGenVillage g, Set<String> wanted, int chunkX, int chunkZ,
            int radius) {
            if (!any(wanted, VILLAGES) || !canMake(wanted, villageBiomes())) {
                return null;
            }
            int spacing = ((AccessorMapGenVillage) g).futureold$spacing();
            int separation = ((AccessorMapGenVillage) g).futureold$separation();
            List<Found> out = new ArrayList<>();
            for (int[] cell : ringCells(Math.floorDiv(chunkX, spacing), Math.floorDiv(chunkZ, spacing), radius)) {
                Random r = cellRandom(world, cell[0], cell[1], 10387312);
                int cx = cell[0] * spacing + r.nextInt(spacing - separation);
                int cz = cell[1] * spacing + r.nextInt(spacing - separation);
                if (((AccessorMapGenStructure) g).futureold$canSpawnAt(cx, cz)) {
                    String id = byBiome(world, cx, cz, VILLAGES, "village_plains");
                    if (wanted.contains(id)) {
                        out.add(found(cx, cz, id));
                    }
                }
            }
            return out;
        }

        /** 26.3's villages the biomes of 1.7.10's villages make (each makes one, plains for one in none). */
        private static Set<String> villageBiomes() {
            Set<String> out = new LinkedHashSet<>();
            for (Object o : MapGenVillage.villageSpawnBiomes) {
                String n = Biomes26.name((BiomeGenBase) o);
                String id = "village_plains";
                for (String v : VILLAGES) {
                    if (LocateData.get().biomeTag("has_structure/" + v).contains(n)) {
                        id = v;
                        break;
                    }
                }
                out.add(id);
            }
            return out;
        }

        /** MapGenScatteredFeature: one chance a cell, the temple 1.7.10 builds in its biome (its Start). */
        private static List<Found> temples(World world, MapGenScatteredFeature g, Set<String> wanted, int chunkX,
            int chunkZ, int radius) {
            if (!any(wanted, TEMPLES)) {
                return null;
            }
            int spacing = ((AccessorMapGenScatteredFeature) g).futureold$spacing();
            int separation = ((AccessorMapGenScatteredFeature) g).futureold$separation();
            List<Found> out = new ArrayList<>();
            for (int[] cell : ringCells(Math.floorDiv(chunkX, spacing), Math.floorDiv(chunkZ, spacing), radius)) {
                Random r = cellRandom(world, cell[0], cell[1], 14357617);
                int cx = cell[0] * spacing + r.nextInt(spacing - separation);
                int cz = cell[1] * spacing + r.nextInt(spacing - separation);
                if (((AccessorMapGenStructure) g).futureold$canSpawnAt(cx, cz)) {
                    BiomeGenBase b = world.getBiomeGenForCoords(cx * 16 + 8, cz * 16 + 8);
                    String id = b == BiomeGenBase.jungle || b == BiomeGenBase.jungleHills ? "jungle_pyramid"
                        : b == BiomeGenBase.swampland ? "swamp_hut" : "desert_pyramid";
                    if (wanted.contains(id)) {
                        out.add(found(cx, cz, id));
                    }
                }
            }
            return out;
        }

        /** MapGenMineshaft: a chance each chunk, by the random MapGenBase seeds for it. */
        private static List<Found> mineshafts(World world, MapGenStructure g, Set<String> wanted, int chunkX,
            int chunkZ, int radius) {
            if (!any(wanted, MINESHAFTS)) {
                return null;
            }
            Random rand = ((AccessorMapGenBase) g).futureold$rand();
            long seed = world.getSeed();
            rand.setSeed(seed);
            long a = rand.nextLong();
            long b = rand.nextLong();
            List<Found> out = new ArrayList<>();
            for (int[] c : ringCells(chunkX, chunkZ, radius)) {
                // MapGenBase.func_151539_a and MapGenStructure.func_151538_a before the test
                rand.setSeed((long) c[0] * a ^ (long) c[1] * b ^ seed);
                rand.nextInt();
                if (((AccessorMapGenStructure) g).futureold$canSpawnAt(c[0], c[1])) {
                    String id = byBiome(world, c[0], c[1], Collections.singletonList("mineshaft_mesa"), "mineshaft");
                    if (wanted.contains(id)) {
                        out.add(found(c[0], c[1], id));
                    }
                }
            }
            return out;
        }

        /** MapGenNetherBridge: one chance a region of 16 by 16 chunks. */
        private static List<Found> fortresses(World world, MapGenStructure g, Set<String> wanted, int chunkX,
            int chunkZ, int radius) {
            if (!wanted.contains("fortress")) {
                return null;
            }
            List<Found> out = new ArrayList<>();
            for (int[] cell : ringCells(chunkX >> 4, chunkZ >> 4, radius)) {
                Random r = new Random((long) (cell[0] ^ cell[1] << 4) ^ world.getSeed());
                r.nextInt();
                if (r.nextInt(3) != 0) {
                    continue;
                }
                int cx = (cell[0] << 4) + 4 + r.nextInt(8);
                int cz = (cell[1] << 4) + 4 + r.nextInt(8);
                if (((AccessorMapGenStructure) g).futureold$canSpawnAt(cx, cz)) {
                    out.add(found(cx, cz, "fortress"));
                }
            }
            return out;
        }

        /** World.setRandomSeed, on a random of its own (the world's is left as it is). */
        private static Random cellRandom(World world, int x, int z, int salt) {
            return new Random((long) x * 341873128712L + (long) z * 132897987541L + world.getWorldInfo().getSeed() + salt);
        }

        /** The first of the structures whose biomes (has_structure/<id>) hold the biome in the chunk, or the default. */
        private static String byBiome(World world, int cx, int cz, List<String> ids, String otherwise) {
            String n = Biomes26.name(world.getWorldChunkManager().getBiomeGenAt(cx * 16 + 8, cz * 16 + 8));
            for (String id : ids) {
                if (LocateData.get().biomeTag("has_structure/" + id).contains(n)) {
                    return id;
                }
            }
            return otherwise;
        }

        private static boolean any(Set<String> wanted, List<String> ids) {
            for (String id : ids) {
                if (wanted.contains(id)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean canMake(Set<String> wanted, Set<String> made) {
            for (String id : made) {
                if (wanted.contains(id)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** The structure's locate position in a chunk: its corner and its structure set's locate offset. */
    static Found found(int chunkX, int chunkZ, String id) {
        int[] offset = LocateData.get().structures.get(id);
        int ox = offset == null ? 0 : offset[0], oz = offset == null ? 0 : offset[2];
        return new Found((chunkX << 4) + ox, (chunkZ << 4) + oz, id);
    }
}
