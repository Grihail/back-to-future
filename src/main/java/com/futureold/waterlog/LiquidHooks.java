package com.futureold.waterlog;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;

/** The checks the liquid mixins make about waterlogged neighbours. */
public final class LiquidHooks {

    private LiquidHooks() {}

    /** Whether a waterlogged cell is a source of this liquid for its neighbour. */
    public static boolean isSourceFor(World world, int px, int py, int pz, int ox, int oy, int oz, Material material) {
        Fluid fluid = WaterlogState.fluid(world, px, py, pz);
        if (fluid == null) {
            return false;
        }
        Block block = fluid.getBlock();
        if (block == null || block.getMaterial() != material) {
            return false;
        }
        int side = Faces.sideTowards(px, py, pz, ox, oy, oz);
        return side >= 0 && Faces.isOpen(world, px, py, pz, side);
    }

    /** As {@link #isSourceFor} for a Forge fluid block: the cell holds the fluid of that block. */
    public static boolean isSourceFor(World world, int px, int py, int pz, int ox, int oy, int oz, Block fluidBlock) {
        Fluid fluid = WaterlogState.fluid(world, px, py, pz);
        if (fluid == null || fluid.getBlock() != fluidBlock) {
            return false;
        }
        int side = Faces.sideTowards(px, py, pz, ox, oy, oz);
        return side >= 0 && Faces.isOpen(world, px, py, pz, side);
    }

    /** Lava next to a waterlogged block holding water hardens as next to water. */
    public static boolean hardenLava(World world, int x, int y, int z) {
        if (!touchesWaterlogged(world, x, y, z)) {
            return false;
        }
        int level = world.getBlockMetadata(x, y, z);
        if (level == 0) {
            world.setBlock(x, y, z, Blocks.obsidian);
        } else if (level <= 4) {
            world.setBlock(x, y, z, Blocks.cobblestone);
        }
        return true;
    }

    private static boolean touchesWaterlogged(World world, int x, int y, int z) {
        return holdsWater(world, x, y, z - 1) || holdsWater(world, x, y, z + 1)
            || holdsWater(world, x - 1, y, z)
            || holdsWater(world, x + 1, y, z)
            || holdsWater(world, x, y + 1, z);
    }

    public static boolean holdsWater(World world, int x, int y, int z) {
        Fluid fluid = WaterlogState.fluid(world, x, y, z);
        Block block = fluid == null ? null : fluid.getBlock();
        return block != null && block.getMaterial() == Material.water;
    }

    /** The top of the fluid in a waterlogged cell: a source, as vanilla water with metadata 0. */
    private static final double SURFACE = 1.0 - BlockLiquid.getLiquidHeightPercent(0);

    /** Whether the box reaches into water of a waterlogged cell. */
    public static boolean boxInWaterlogged(World world, AxisAlignedBB box) {
        int minX = MathHelper.floor_double(box.minX);
        int maxX = MathHelper.floor_double(box.maxX + 1.0);
        int minY = MathHelper.floor_double(box.minY);
        int maxY = MathHelper.floor_double(box.maxY + 1.0);
        int minZ = MathHelper.floor_double(box.minZ);
        int maxZ = MathHelper.floor_double(box.maxZ + 1.0);
        for (int x = minX; x < maxX; x++) {
            for (int y = minY; y < maxY; y++) {
                for (int z = minZ; z < maxZ; z++) {
                    if (holdsWater(world, x, y, z) && box.maxY >= y + SURFACE) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether the block holds back flowing liquid instead of being washed away. */
    public static boolean blocksFlow(World world, int x, int y, int z) {
        return WaterlogState.isWaterlogged(world, x, y, z)
            || Waterlog.canHold(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
    }

    /** The fluid block of a waterlogged cell holding water, or null (the view position for the fog). */
    public static Block waterAt(World world, int x, int y, int z) {
        return holdsWater(world, x, y, z) ? WaterlogState.fluid(world, x, y, z)
            .getBlock() : null;
    }

    /** Whether the box touches a waterlogged cell holding water (as {@code World.isAnyLiquid} looks for liquid). */
    public static boolean boxTouchesWaterlogged(World world, AxisAlignedBB box) {
        int minX = MathHelper.floor_double(box.minX);
        int maxX = MathHelper.floor_double(box.maxX + 1.0);
        int minY = MathHelper.floor_double(box.minY);
        int maxY = MathHelper.floor_double(box.maxY + 1.0);
        int minZ = MathHelper.floor_double(box.minZ);
        int maxZ = MathHelper.floor_double(box.maxZ + 1.0);
        for (int x = minX; x < maxX; x++) {
            for (int y = minY; y < maxY; y++) {
                for (int z = minZ; z < maxZ; z++) {
                    if (holdsWater(world, x, y, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether the entity's eyes are in a waterlogged cell holding water. */
    public static boolean eyesInWaterlogged(Entity entity) {
        double eyes = entity.posY + entity.getEyeHeight();
        int x = MathHelper.floor_double(entity.posX);
        int y = MathHelper.floor_double(eyes);
        int z = MathHelper.floor_double(entity.posZ);
        return holdsWater(entity.worldObj, x, y, z);
    }
}
