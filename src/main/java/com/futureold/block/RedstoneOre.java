package com.futureold.block;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.util.Facing;
import net.minecraft.world.World;

/** Deepslate redstone ore: lights up on hit, step or click, goes out on a random tick; lit state is its own meta. */
final class RedstoneOre {

    private RedstoneOre() {}

    static boolean is(Variants variants, int meta) {
        return "redstone_ore".equals(variants.get(meta).special);
    }

    static boolean lit(Variants variants, int meta) {
        return variants.get(meta).base != null;
    }

    /** 26.3's interact: dust, and lit if it is not. */
    static void interact(World world, int x, int y, int z, Block block, Variants variants) {
        particles(world, x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (!lit(variants, meta)) {
            int lit = variants.stateRow(meta);
            if (lit >= 0) {
                world.setBlock(x, y, z, block, lit, 3);
            }
        }
    }

    /** 26.3's randomTick: a lit ore goes out (unlit, it does not tick in 26.3; here nothing happens). */
    static void randomTick(World world, int x, int y, int z, Block block, Variants variants, int meta) {
        if (lit(variants, meta)) {
            world.setBlock(x, y, z, block, variants.withVariant(variants.index(meta), variants.state(meta)), 3);
        }
    }

    /** 26.3's spawnParticles: a red dust just off each face no solid block covers (none on the server). */
    static void particles(World world, int x, int y, int z) {
        if (!world.isRemote) {
            return;
        }
        Random random = world.rand;
        for (int side = 0; side < 6; side++) {
            int ox = Facing.offsetsXForSide[side];
            int oy = Facing.offsetsYForSide[side];
            int oz = Facing.offsetsZForSide[side];
            if (world.getBlock(x + ox, y + oy, z + oz)
                .isOpaqueCube()) {
                continue;
            }
            double dx = ox != 0 ? 0.5D + 0.5625D * ox : random.nextFloat();
            double dy = oy != 0 ? 0.5D + 0.5625D * oy : random.nextFloat();
            double dz = oz != 0 ? 0.5D + 0.5625D * oz : random.nextFloat();
            // DustParticleOptions.REDSTONE: 1.7.10's reddust with no color is red
            world.spawnParticle("reddust", x + dx, y + dy, z + dz, 0.0D, 0.0D, 0.0D);
        }
    }
}
