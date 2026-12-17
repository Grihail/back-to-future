package com.futureold.worldgen.platform;

import java.util.List;
import java.util.Random;

import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.chunk.Chunk;

/**
 * The chunk manager of a world "Default (26.3)" (its overworld: {@link WorldType26#getChunkManager}): what other mods
 * ask of the biomes before and after a chunk is made (structures by world.getWorldChunkManager().getBiomeGenAt, villages
 * by areBiomesViable, a spawn by findBiomePosition) is 26.3's land in 1.7.10's biomes ({@link VanillaBiomes}), the same
 * function as the chunks' biome arrays ({@link Terrain26#vanillaBiome}): for every column getBiomeGenAt is the chunk's
 * biome there, before the chunk is made and after. As 1.7.10's: blocks for getBiomeGenAt and loadBlockGeneratorData,
 * quarts (its GenLayer's scale) for getBiomesForGeneration, areBiomesViable and findBiomePosition.
 * <p>
 * The client has no seed: it answers from the chunks it has (their arrays are the server's), else plains.
 */
public final class WorldChunkManager26 extends WorldChunkManager {

    private final World world;

    public WorldChunkManager26(World world) {
        this.world = world;
    }

    /** The world's generator (the server's), or null (the client, or before the generator is made). */
    private Terrain26 terrain() {
        return Locate26.terrain(world);
    }

    /** The 1.7.10 biome of a quart column. */
    private BiomeGenBase quart(Terrain26 terrain, int quartX, int quartZ) {
        if (terrain != null) {
            return terrain.vanillaBiome(quartX, quartZ);
        } else if (world.isRemote) {
            int x = quartX << 2, z = quartZ << 2;
            if (world.getChunkProvider()
                .chunkExists(x >> 4, z >> 4)) {
                Chunk c = world.getChunkFromChunkCoords(x >> 4, z >> 4);
                BiomeGenBase b = BiomeGenBase.getBiome(c.getBiomeArray()[(z & 15) << 4 | x & 15] & 255);
                if (b != null) {
                    return b;
                }
            }
        }
        return BiomeGenBase.plains;
    }

    @Override
    public BiomeGenBase getBiomeGenAt(int x, int z) {
        return quart(terrain(), x >> 2, z >> 2);
    }

    @Override
    public float[] getRainfall(float[] out, int x, int z, int width, int depth) {
        if (out == null || out.length < width * depth) {
            out = new float[width * depth];
        }
        Terrain26 terrain = terrain();
        for (int i = 0; i < width * depth; i++) {
            out[i] = Math.min(1.0F, quart(terrain, x + i % width >> 2, z + i / width >> 2).getIntRainfall() / 65536.0F);
        }
        return out;
    }

    @Override
    public BiomeGenBase[] getBiomesForGeneration(BiomeGenBase[] out, int quartX, int quartZ, int width, int depth) {
        if (out == null || out.length < width * depth) {
            out = new BiomeGenBase[width * depth];
        }
        Terrain26 terrain = terrain();
        for (int i = 0; i < width * depth; i++) {
            out[i] = quart(terrain, quartX + i % width, quartZ + i / width);
        }
        return out;
    }

    @Override
    public BiomeGenBase[] loadBlockGeneratorData(BiomeGenBase[] out, int x, int z, int width, int depth) {
        return getBiomeGenAt(out, x, z, width, depth, true);
    }

    @Override
    public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] out, int x, int z, int width, int depth, boolean cache) {
        if (out == null || out.length < width * depth) {
            out = new BiomeGenBase[width * depth];
        }
        Terrain26 terrain = terrain();
        for (int i = 0; i < width * depth; i++) {
            out[i] = quart(terrain, x + i % width >> 2, z + i / width >> 2);
        }
        return out;
    }

    @Override
    public boolean areBiomesViable(int x, int z, int radius, List<BiomeGenBase> allowed) {
        Terrain26 terrain = terrain();
        for (int qz = z - radius >> 2; qz <= z + radius >> 2; qz++) {
            for (int qx = x - radius >> 2; qx <= x + radius >> 2; qx++) {
                if (!allowed.contains(quart(terrain, qx, qz))) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public ChunkPosition findBiomePosition(int x, int z, int radius, List<BiomeGenBase> allowed, Random random) {
        Terrain26 terrain = terrain();
        ChunkPosition found = null;
        int count = 0;
        for (int qz = z - radius >> 2; qz <= z + radius >> 2; qz++) {
            for (int qx = x - radius >> 2; qx <= x + radius >> 2; qx++) {
                if (allowed.contains(quart(terrain, qx, qz)) && (found == null || random.nextInt(count + 1) == 0)) {
                    found = new ChunkPosition(qx << 2, 0, qz << 2);
                    count++;
                }
            }
        }
        return found;
    }

    @Override
    public void cleanupCache() {}
}
