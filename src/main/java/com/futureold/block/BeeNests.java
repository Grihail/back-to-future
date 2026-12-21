package com.futureold.block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.futureold.content.Refs;
import com.futureold.entity.EntityBee;

/** Bee nests on trees grown from saplings near flowers, like 26.3's *_bees_005 trees. */
public final class BeeNests {

    /** BeehiveDecorator.SPAWN_DIRECTIONS: the horizontal ones (north, east, south, west) but north. */
    private static final int[][] SPAWN_DIRECTIONS = { { 1, 0 }, { 0, 1 }, { -1, 0 } };

    private BeeNests() {}

    /** TreeGrower.hasFlowers: a block of the flowers tag within 2 about the sapling and 1 up and down. */
    public static boolean hasFlowers(World world, int x, int y, int z) {
        List<String> flowers = EntityBee.data().flowers;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    Block b = world.getBlock(x + dx, y + dy, z + dz);
                    if (b instanceof BlockDoublePlant) {
                        int type = ((BlockDoublePlant) b).func_149885_e(world, x + dx, y + dy, z + dz);
                        for (String ref : flowers) {
                            if (Refs.matches(ref, b, type)) {
                                return true;
                            }
                        }
                    } else if (ModBlocks.isAnyBlock(flowers, world, x + dx, y + dy, z + dz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Puts a nest with 2-3 bees south of the trunk under the lowest leaves, with the given chance. */
    static void decorate(World world, Random random, List<int[]> logs, List<int[]> leaves, float probability) {
        if (logs.isEmpty() || random.nextFloat() >= probability) {
            return;
        }
        Comparator<int[]> byY = Comparator.comparingInt(p -> p[1]);
        logs.sort(byY);
        leaves.sort(byY);
        int hiveY = !leaves.isEmpty() ? Math.max(leaves.get(0)[1] - 1, logs.get(0)[1] + 1)
            : Math.min(logs.get(0)[1] + 1 + random.nextInt(3), logs.get(logs.size() - 1)[1]);
        List<int[]> placements = new ArrayList<>();
        for (int[] p : logs) {
            if (p[1] == hiveY) {
                for (int[] d : SPAWN_DIRECTIONS) {
                    placements.add(new int[] { p[0] + d[0], p[1], p[2] + d[1] });
                }
            }
        }
        Collections.shuffle(placements, random);
        for (int[] p : placements) {
            if (world.isAirBlock(p[0], p[1], p[2]) && world.isAirBlock(p[0], p[1], p[2] + 1)) {
                Block nest = ModBlocks.get("bee_nest");
                // Facing south (1.7.10's 0)
                world.setBlock(p[0], p[1], p[2], nest, 0, 2);
                BlockBeehive.Tile t = BlockBeehive.tile(world, p[0], p[1], p[2]);
                if (t != null) {
                    int numBees = 2 + random.nextInt(2);
                    for (int i = 0; i < numBees; i++) {
                        t.storeNewBee(random.nextInt(599));
                    }
                }
                return;
            }
        }
    }

    /** Called when a vanilla oak or birch grows from a sapling; finds its logs and leaves and maybe adds a nest. */
    public static void grownVanilla(World world, int x, int y, int z, Random random) {
        Block at = world.getBlock(x, y, z);
        if (at != Blocks.log && at != Blocks.log2) {
            return;
        }
        Set<Long> seen = new HashSet<>();
        List<int[]> logs = new ArrayList<>();
        List<int[]> leaves = new ArrayList<>();
        Deque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] { x, y, z, 0 });
        seen.add(key(x, y, z));
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            Block b = world.getBlock(p[0], p[1], p[2]);
            boolean log = b == Blocks.log || b == Blocks.log2;
            if (log) {
                logs.add(p);
            } else {
                leaves.add(p);
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        int nx = p[0] + dx;
                        int ny = p[1] + dy;
                        int nz = p[2] + dz;
                        if (Math.abs(nx - x) > 16 || Math.abs(nz - z) > 16
                            || ny < y
                            || ny > y + 32
                            || !seen.add(key(nx, ny, nz))) {
                            continue;
                        }
                        Block n = world.getBlock(nx, ny, nz);
                        int d = log ? 0 : p[3];
                        if (n == Blocks.log || n == Blocks.log2) {
                            queue.add(new int[] { nx, ny, nz, 0 });
                        } else if (n.getMaterial() == Material.leaves && d < 6
                            && (world.getBlockMetadata(nx, ny, nz) & 4) == 0) {
                                queue.add(new int[] { nx, ny, nz, d + 1 });
                            }
                    }
                }
            }
        }
        if (world.getBlock(x, y - 1, z) == Blocks.dirt) {
            logs.add(new int[] { x, y - 1, z });
        }
        decorate(world, random, logs, leaves, 0.05F);
    }

    private static long key(int x, int y, int z) {
        return (long) x & 0x3FFFFFFL | ((long) z & 0x3FFFFFFL) << 26 | ((long) y & 0xFFFL) << 52;
    }
}
