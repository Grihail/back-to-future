package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.futureold.compat.Height;

/** Bone meal on nylium: scatters roots, fungi, sprouts and twisting vines around. */
final class NyliumGrowth {

    private NyliumGrowth() {}

    static void grow(World world, Random r, int x, int y, int z, boolean warped) {
        Block nylium = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        String[] ids;
        int[] weights;
        if (warped) {
            ids = new String[] { "warped_roots", "crimson_roots", "warped_fungus", "crimson_fungus" };
            weights = new int[] { 85, 1, 13, 1 };
        } else {
            ids = new String[] { "crimson_roots", "crimson_fungus", "warped_fungus" };
            weights = new int[] { 87, 11, 1 };
        }
        scatter(world, r, x, y, z, nylium, meta, ids, weights);
        if (warped) {
            scatter(world, r, x, y, z, nylium, meta, new String[] { "nether_sprouts" }, new int[] { 1 });
            if (r.nextInt(8) == 0) {
                twistingVines(world, r, x, y + 1, z);
            }
        }
    }

    /** 26.3's trapezoid -2..2 with no plateau: the sum of two picks of 0..2, less 2. */
    private static int trapezoid(Random r) {
        return r.nextInt(3) + r.nextInt(3) - 2;
    }

    private static void scatter(World world, Random r, int x, int y, int z, Block nylium, int meta, String[] ids,
        int[] weights) {
        int total = 0;
        for (int w : weights) {
            total += w;
        }
        for (int i = 0; i < 9; i++) {
            int px = x + trapezoid(r);
            int pz = z + trapezoid(r);
            int py = y + 1;
            // The pick is made for every try, as the weighted provider is
            int pick = r.nextInt(total);
            String id = ids[0];
            for (int k = 0; k < ids.length; k++) {
                if (pick < weights[k]) {
                    id = ids[k];
                    break;
                }
                pick -= weights[k];
            }
            if (world.getBlock(px, py - 1, pz) != nylium || world.getBlockMetadata(px, py - 1, pz) != meta
                || !world.isAirBlock(px, py, pz)) {
                continue;
            }
            Block plant = ModBlocks.get(id);
            int pm = ModBlocks.metaOf(id);
            if (plant != null && plant.canPlaceBlockAt(world, px, py, pz)) {
                world.setBlock(px, py, pz, plant, pm, 2);
            }
        }
    }

    /** 26.3's twisting vines column of the bone meal: a plant of 0 to 3 blocks, then a tip aged 17 to 25. */
    private static void twistingVines(World world, Random r, int x, int y, int z) {
        Block head = ModBlocks.get("twisting_vines");
        Block body = ModBlocks.get("twisting_vines_plant");
        if (head == null || body == null) {
            return;
        }
        for (int i = 0; i < 9; i++) {
            int px = x + r.nextInt(7) - 3;
            int py = y + r.nextInt(3) - 1;
            int pz = z + r.nextInt(7) - 3;
            // Down to what is not air (32 at most), then the place above it
            int steps = 0;
            py--;
            while (steps < 32 && py > Height.minY(world) && world.isAirBlock(px, py, pz)) {
                py--;
                steps++;
            }
            py++;
            if (!world.isAirBlock(px, py, pz) || !groundForVines(world, px, py - 1, pz)) {
                continue;
            }
            int w = r.nextInt(15);
            int height = w < 10 ? r.nextInt(2) : w < 12 ? 1 + r.nextInt(3) : 0;
            int k = 0;
            for (; k < height && world.isAirBlock(px, py + k, pz); k++) {
                world.setBlock(px, py + k, pz, body, 0, 2);
            }
            if (world.isAirBlock(px, py + k, pz)) {
                world.setBlock(px, py + k, pz, head, 0, 2);
                TileAge te = TileAge.at(world, px, py + k, pz);
                if (te != null) {
                    te.age = 17 + r.nextInt(9);
                }
            }
        }
    }

    private static boolean groundForVines(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.netherrack) {
            return true;
        }
        String id = ModBlocks.idAt(world, x, y, z);
        return "warped_nylium".equals(id) || "warped_wart_block".equals(id);
    }

}
