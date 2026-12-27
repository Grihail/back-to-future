package com.futureold.worldgen.platform;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** First light for chunks we generate: lights every block, once the neighbors within two chunks are loaded. */
final class FirstLight {

    private final ChunkProvider26 provider;
    /** Chunks whose own light is spread and that wait for their neighbours' (Chunk.isLightPopulated comes then). */
    private final Set<Long> spread = new HashSet<>();

    FirstLight(ChunkProvider26 provider) {
        this.provider = provider;
    }

    private static long key(Chunk c) {
        return (long) c.xPosition << 32 | c.zPosition & 0xFFFFFFFFL;
    }

    void forget(Chunk chunk) {
        spread.remove(key(chunk));
    }

    /** Replaces Chunk.func_150809_p; returns true when handled now or later. */
    boolean light(Chunk chunk) {
        if (!chunk.isTerrainPopulated) {
            chunk.isTerrainPopulated = true;
            chunk.setChunkModified();
            return true;
        }
        World world = provider.world;
        int cx = chunk.xPosition, cz = chunk.zPosition;
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (!world.getChunkProvider().chunkExists(cx + dx, cz + dz)) {
                    return true;
                }
            }
        }
        LightSpread block = new LightSpread(world, EnumSkyBlock.Block);
        LightSpread sky = world.provider.hasNoSky ? null : new LightSpread(world, EnumSkyBlock.Sky);
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                Chunk c = world.getChunkFromChunkCoords(cx + dx, cz + dz);
                if (c.isLightPopulated || !spread.add(key(c))) {
                    continue;
                }
                seedBlocks(c, block);
                if (sky != null) {
                    seedSky(c, sky);
                }
            }
        }
        block.spread();
        if (sky != null) {
            sky.spread();
        }
        chunk.isLightPopulated = true;
        chunk.setChunkModified();
        return true;
    }

    private void seedBlocks(Chunk c, LightSpread light) {
        int x0 = c.xPosition << 4, z0 = c.zPosition << 4;
        for (ExtendedBlockStorage s : c.getBlockStorageArray()) {
            if (s == null || s.isEmpty()) {
                continue;
            }
            int y0 = s.getYLocation();
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (s.getBlockByExtId(x, y, z)
                            .getLightValue() > 0) {
                            light.seed(x0 + x, y0 + y, z0 + z);
                        }
                    }
                }
            }
        }
        Map<Integer, int[]> byMeta = provider.takeLights(c.xPosition, c.zPosition);
        if (byMeta != null) {
            for (Map.Entry<Integer, int[]> e : byMeta.entrySet()) {
                int y0 = e.getKey() << 4;
                for (int i : e.getValue()) {
                    light.seed(x0 + (i & 15), y0 + (i >> 8), z0 + (i >> 4 & 15));
                }
            }
        }
    }

    /** Seeds sky light down each column and sideways where a neighbor column is taller. */
    private static void seedSky(Chunk c, LightSpread light) {
        int x0 = c.xPosition << 4, z0 = c.zPosition << 4;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int h = c.getHeightValue(x, z);
                int around = Math.max(Math.max(height(light, x0 + x - 1, z0 + z), height(light, x0 + x + 1, z0 + z)),
                    Math.max(height(light, x0 + x, z0 + z - 1), height(light, x0 + x, z0 + z + 1)));
                for (int y = h; y < Math.min(around, light.maxY + 1); y++) {
                    light.push(x0 + x, y, z0 + z);
                }
                for (int y = h - 1; y >= light.minY && c.getSavedLightValue(EnumSkyBlock.Sky, x, y, z) > 1; y--) {
                    light.push(x0 + x, y, z0 + z);
                }
            }
        }
    }

    private static int height(LightSpread light, int x, int z) {
        Chunk c = light.chunk(x, z);
        return c == null ? 0 : c.getHeightValue(x & 15, z & 15);
    }
}
