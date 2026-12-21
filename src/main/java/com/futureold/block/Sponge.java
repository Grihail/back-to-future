package com.futureold.block;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

import com.futureold.FutureOld;
import com.futureold.waterlog.Waterlog;

/** Sponge as in 26.3: soaks up water within 6 steps and turns wet. */
public final class Sponge {

    private Sponge() {}

    public static void tryAbsorb(World world, int x, int y, int z) {
        if (world.isRemote || !absorb(world, x, y, z)) {
            return;
        }
        String wet = "wet_sponge";
        world.setBlock(x, y, z, ModBlocks.get(wet), ModBlocks.metaOf(wet), 2);
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, FutureOld.MOD_ID + ":block.sponge.absorb", 1.0F, 1.0F);
    }

    /** BlockPos.breadthFirstTraversal(pos, 6, 65): true when some water went. */
    private static boolean absorb(World world, int x, int y, int z) {
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        queue.add(new int[] { x, y, z, 0 });
        seen.add(key(x, y, z));
        int taken = 0;
        while (!queue.isEmpty() && taken < 64) {
            int[] p = queue.poll();
            if (p[3] > 0 && !take(world, p[0], p[1], p[2])) {
                continue;
            }
            if (p[3] > 0) {
                taken++;
            }
            if (p[3] >= 6) {
                continue;
            }
            for (int s = 0; s < 6; s++) {
                int nx = p[0] + Facing.offsetsXForSide[s];
                int ny = p[1] + Facing.offsetsYForSide[s];
                int nz = p[2] + Facing.offsetsZForSide[s];
                if (seen.add(key(nx, ny, nz))) {
                    queue.add(new int[] { nx, ny, nz, p[3] + 1 });
                }
            }
        }
        return taken > 0;
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) y & 0xFFF) << 26 | (long) z & 0x3FFFFFF;
    }

    /** Takes the water at a place: true when there was some. */
    private static boolean take(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b.getMaterial() == Material.water && (b == Blocks.water || b == Blocks.flowing_water)) {
            world.setBlock(x, y, z, Blocks.air, 0, 3);
            return true;
        }
        if (b instanceof BlockSeaPlant) {
            b.dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
            world.setBlock(x, y, z, Blocks.air, 0, 3);
            return true;
        }
        if (Waterlog.isWaterlogged(world, x, y, z)) {
            Waterlog.setWaterlogged(world, x, y, z, false);
            return true;
        }
        return false;
    }

}
