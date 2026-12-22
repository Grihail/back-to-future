package com.futureold.compat.angelica;

import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.NibbleArray;

import com.futureold.compat.Height;

/** Sky light of a section the client does not have (a full chunk packet leaves out all-air sections): as vanilla's Chunk.getSavedLightValue, 15 from the column's height map up, 0 below it. */
public final class MissingSections {

    /** All dark: only read, never written. */
    private static final NibbleArray DARK = new NibbleArray(4096, 4);

    private MissingSections() {}

    /** The sky light to draw the section with, or null for Celeritas's own (15 everywhere). */
    public static NibbleArray sky(World world, int cx, int sy, int cz) {
        if (world == null || world.provider.hasNoSky || Height.isCubic(world)) {
            return null;
        }
        Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
        if (chunk == null || chunk.isEmpty()) {
            return null;
        }
        int y0 = sy << 4;
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int h = chunk.getHeightValue(x, z);
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
        }
        if (y0 >= high) {
            return null;
        }
        if (y0 + 16 <= low) {
            return DARK;
        }
        NibbleArray sky = new NibbleArray(4096, 4);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                for (int y = Math.max(0, chunk.getHeightValue(x, z) - y0); y < 16; y++) {
                    sky.set(x, y, z, 15);
                }
            }
        }
        return sky;
    }
}
