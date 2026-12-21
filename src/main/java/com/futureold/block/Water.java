package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.futureold.waterlog.Waterlog;

/** Water as 26.3 sees it: a water block, or a block holding water (waterlog/Waterlog). */
public final class Water {

    private Water() {}

    /** A still or flowing water source (level 0). */
    public static boolean isSource(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        return b.getMaterial() == Material.water && world.getBlockMetadata(x, y, z) == 0;
    }

    /** Any water in the cell: a water block of any level, or a waterlogged block. */
    public static boolean has(World world, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial() == Material.water || Waterlog.isWaterlogged(world, x, y, z);
    }

    /** 26.3's coral scanForWater: water in the cell itself (waterlogged) or next to it. */
    public static boolean nextTo(World world, int x, int y, int z) {
        if (Waterlog.isWaterlogged(world, x, y, z)) {
            return true;
        }
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            if (has(world, x + d.offsetX, y + d.offsetY, z + d.offsetZ)) {
                return true;
            }
        }
        return false;
    }

    /** True if water touches the block on a side that is not a full face. */
    public static boolean touches(World world, int x, int y, int z) {
        for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
            int nx = x + d.offsetX;
            int ny = y + d.offsetY;
            int nz = z + d.offsetZ;
            Block b = world.getBlock(nx, ny, nz);
            if (b.getMaterial() == Material.water
                || Waterlog.isWaterlogged(world, nx, ny, nz) && !b.isSideSolid(world, nx, ny, nz, d.getOpposite())) {
                return true;
            }
        }
        return false;
    }

}
