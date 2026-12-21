package com.futureold.block;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/** Bone meal on a moss block spreads moss and plants around it. */
final class MossPatch {

    /** moss_replaceable of 26.3 among the mod's blocks (stone, dirts, grass and mycelium are vanilla's). */
    private static final Set<String> REPLACEABLE = new HashSet<>(
        Arrays.asList(
            "granite",
            "diorite",
            "andesite",
            "tuff",
            "deepslate",
            "cave_vines",
            "cave_vines_plant",
            "rooted_dirt",
            "mud",
            "muddy_mangrove_roots",
            "moss_block",
            "pale_moss_block"));
    /** moss_vegetation and pale_moss_vegetation: the plants and their weights. */
    private static final String[] PLANTS = { "flowering_azalea", "azalea", "moss_carpet", "short_grass", "tall_grass" };
    private static final int[] WEIGHTS = { 4, 7, 25, 50, 10 };
    private static final String[] PALE_PLANTS = { "pale_moss_carpet", "short_grass", "tall_grass" };
    private static final int[] PALE_WEIGHTS = { 25, 25, 10 };

    private MossPatch() {}

    private static boolean replaceable(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b == Blocks.stone && world.getBlockMetadata(x, y, z) == 0 || b == Blocks.dirt
            || b == Blocks.grass
            || b == Blocks.mycelium) {
            return true;
        }
        return REPLACEABLE.contains(ModBlocks.idAt(world, x, y, z));
    }

    static void grow(World world, Random random, int x, int y, int z, boolean pale) {
        String ground = pale ? "pale_moss_block" : "moss_block";
        int oy = y + 1;
        int xr = 1 + random.nextInt(2) + 1;
        int zr = 1 + random.nextInt(2) + 1;
        for (int dx = -xr; dx <= xr; dx++) {
            boolean xEdge = dx == -xr || dx == xr;
            for (int dz = -zr; dz <= zr; dz++) {
                boolean zEdge = dz == -zr || dz == zr;
                if (xEdge && zEdge || (xEdge || zEdge) && random.nextFloat() > 0.75F) {
                    continue;
                }
                int px = x + dx;
                int pz = z + dz;
                int py = oy;
                for (int i = 0; world.isAirBlock(px, py, pz) && i < 5; i++) {
                    py--;
                }
                for (int i = 0; !world.isAirBlock(px, py, pz) && i < 5; i++) {
                    py++;
                }
                if (!world.isAirBlock(px, py, pz) || !world.getBlock(px, py - 1, pz)
                    .isSideSolid(world, px, py - 1, pz, ForgeDirection.UP)) {
                    continue;
                }
                // depth 1: the floor block becomes moss (or is moss already)
                if (!ground.equals(ModBlocks.idAt(world, px, py - 1, pz))) {
                    if (!replaceable(world, px, py - 1, pz)) {
                        continue;
                    }
                    world.setBlock(px, py - 1, pz, ModBlocks.get(ground), ModBlocks.metaOf(ground), 2);
                }
                if (random.nextFloat() < 0.6F) {
                    plant(world, random, px, py, pz, pale ? PALE_PLANTS : PLANTS, pale ? PALE_WEIGHTS : WEIGHTS);
                }
            }
        }
    }

    /** 26.3's simple_block: a plant by weight, where it can stand. */
    private static void plant(World world, Random random, int x, int y, int z, String[] plants, int[] weights) {
        int total = 0;
        for (int w : weights) {
            total += w;
        }
        int r = random.nextInt(total);
        int k = 0;
        while (r >= weights[k]) {
            r -= weights[k++];
        }
        switch (plants[k]) {
            case "short_grass":
                if (Blocks.tallgrass.canPlaceBlockAt(world, x, y, z)) {
                    world.setBlock(x, y, z, Blocks.tallgrass, 1, 2);
                }
                break;
            case "tall_grass":
                if (Blocks.double_plant.canPlaceBlockAt(world, x, y, z) && world.isAirBlock(x, y + 1, z)) {
                    world.setBlock(x, y, z, Blocks.double_plant, 2, 2);
                    world.setBlock(x, y + 1, z, Blocks.double_plant, 8, 2);
                }
                break;
            default:
                Block b = ModBlocks.get(plants[k]);
                if (b.canPlaceBlockAt(world, x, y, z)) {
                    world.setBlock(x, y, z, b, ModBlocks.metaOf(plants[k]), 2);
                }
                break;
        }
    }

}
