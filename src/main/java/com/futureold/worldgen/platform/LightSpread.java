package com.futureold.worldgen.platform;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/** Spreads block or sky light from given blocks within loaded chunks. */
final class LightSpread {

    private final World world;
    private final EnumSkyBlock kind;
    private final int minY, maxY;
    private int[] queue = new int[3 * 1024];
    private int head, tail;
    private final Map<Long, Chunk> chunks = new HashMap<>();

    LightSpread(World world, EnumSkyBlock kind) {
        this.world = world;
        this.kind = kind;
        this.minY = com.futureold.compat.Height.minY(world);
        this.maxY = com.futureold.compat.Height.maxY(world);
    }

    /** The loaded chunk of a block, or null. */
    Chunk chunk(int x, int z) {
        long k = (long) (x >> 4) << 32 | z >> 4 & 0xFFFFFFFFL;
        Chunk c = chunks.get(k);
        if (c == null && !chunks.containsKey(k)) {
            c = world.getChunkProvider().chunkExists(x >> 4, z >> 4) ? world.getChunkFromChunkCoords(x >> 4, z >> 4) : null;
            chunks.put(k, c);
        }
        return c;
    }

    /** A block whose light (set already) goes on to its neighbours. */
    void push(int x, int y, int z) {
        if (tail + 3 > queue.length) {
            queue = Arrays.copyOf(queue, queue.length * 2);
        }
        queue[tail++] = x;
        queue[tail++] = y;
        queue[tail++] = z;
    }

    /** A block giving light (block light). */
    void seed(int x, int y, int z) {
        Chunk c = chunk(x, z);
        if (c == null || y < minY || y > maxY) {
            return;
        }
        int emission = c.getBlock(x & 15, y, z & 15).getLightValue(world, x, y, z);
        int current = c.getSavedLightValue(kind, x & 15, y, z & 15);
        if (emission > current) {
            c.setLightValue(kind, x & 15, y, z & 15, emission);
        }
        if (Math.max(emission, current) > 1) {
            push(x, y, z);
        }
    }

    private static final int[] DX = { 1, -1, 0, 0, 0, 0 }, DY = { 0, 0, 1, -1, 0, 0 }, DZ = { 0, 0, 0, 0, 1, -1 };

    void spread() {
        while (head < tail) {
            int x = queue[head++], y = queue[head++], z = queue[head++];
            int v = chunk(x, z).getSavedLightValue(kind, x & 15, y, z & 15);
            if (v <= 1) {
                continue;
            }
            for (int d = 0; d < 6; d++) {
                int nx = x + DX[d], ny = y + DY[d], nz = z + DZ[d];
                if (ny < minY || ny > maxY) {
                    continue;
                }
                Chunk nc = chunk(nx, nz);
                if (nc == null) {
                    continue;
                }
                int cur = nc.getSavedLightValue(kind, nx & 15, ny, nz & 15);
                if (cur >= v - 1) {
                    continue;
                }
                net.minecraft.block.Block b = nc.getBlock(nx & 15, ny, nz & 15);
                int emission = b.getLightValue(world, nx, ny, nz);
                int opacity = b.getLightOpacity(world, nx, ny, nz);
                if (opacity >= 15 && emission > 0) { // computeLightValue does so for the sky's light too
                    opacity = 1;
                }
                opacity = Math.max(1, opacity);
                if (opacity >= 15) {
                    continue;
                }
                int value = kind == EnumSkyBlock.Block ? Math.max(v - opacity, emission) : v - opacity;
                if (value > cur) {
                    nc.setLightValue(kind, nx & 15, ny, nz & 15, value);
                    push(nx, ny, nz);
                }
            }
        }
    }
}
