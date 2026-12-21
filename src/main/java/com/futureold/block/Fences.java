package com.futureold.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

/** How fences join, as 26.3: same kind of fences, gates along the line, and full faces of other blocks. */
public final class Fences {

    /** x, y, z of the fence asking, and 1 while it asks; one per thread (Angelica draws on several). */
    private static final ThreadLocal<int[]> AT = ThreadLocal.withInitial(() -> new int[4]);

    private Fences() {}

    /** The fence whose connections are being asked. */
    public static void at(int x, int y, int z) {
        int[] a = AT.get();
        a[0] = x;
        a[1] = y;
        a[2] = z;
        a[3] = 1;
    }

    public static void done() {
        AT.get()[3] = 0;
    }

    public static boolean connects(Block fence, IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockFence) {
            return (b.getMaterial() == Material.wood) == (fence.getMaterial() == Material.wood);
        }
        ForgeDirection dir = direction(fence, world, x, y, z);
        if (b instanceof BlockFenceGate) {
            // A gate across x (meta 0 or 2) joins fences east and west of it
            boolean alongX = (world.getBlockMetadata(x, y, z) & 1) == 0;
            return dir == null || (dir.offsetX != 0) == alongX;
        }
        if (exception(b)) {
            return false;
        }
        return sturdy(b, world, x, y, z, dir);
    }

    /** 26.3's isExceptionForConnection: leaves, pumpkins and melons, the barrier, shulker boxes. */
    static boolean exception(Block b) {
        Material m = b.getMaterial();
        return m == Material.leaves || m == Material.gourd || b instanceof BlockBarrier || b instanceof BlockShulkerBox;
    }

    /** A full face of b, the one towards the asker that looks along dir (unknown: any full cube). */
    static boolean sturdy(Block b, IBlockAccess world, int x, int y, int z, ForgeDirection dir) {
        ForgeDirection face = dir == null ? ForgeDirection.UNKNOWN : dir.getOpposite();
        if (face != ForgeDirection.UNKNOWN && b.isSideSolid(world, x, y, z, face)) {
            return true;
        }
        // Full cubes that are not opaque (glass, ice, the mod's see-through blocks) have full faces too
        return b.renderAsNormalBlock() && b.getMaterial()
            .blocksMovement()
            && b.getBlockBoundsMinX() == 0
            && b.getBlockBoundsMaxX() == 1
            && b.getBlockBoundsMinY() == 0
            && b.getBlockBoundsMaxY() == 1
            && b.getBlockBoundsMinZ() == 0
            && b.getBlockBoundsMaxZ() == 1 || b instanceof BlockCube;
    }

    /** 26.3's WallBlock.connectsTo: any wall, panes and bars, gates along the line, full faces. */
    public static boolean wallConnects(Block wall, IBlockAccess world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockWall || b instanceof BlockPane) {
            return true;
        }
        ForgeDirection dir = direction(wall, world, x, y, z);
        if (b instanceof BlockFenceGate) {
            boolean alongX = (world.getBlockMetadata(x, y, z) & 1) == 0;
            return dir == null || (dir.offsetX != 0) == alongX;
        }
        return !exception(b) && sturdy(b, world, x, y, z, dir);
    }

    /** 26.3's IronBarsBlock.attachsTo (panes and bars): panes, bars and walls, full faces. */
    public static boolean paneConnects(IBlockAccess world, int x, int y, int z, ForgeDirection dir) {
        Block b = world.getBlock(x, y, z);
        if (b instanceof BlockPane || b instanceof BlockWall) {
            return true;
        }
        return !exception(b) && sturdy(b, world, x, y, z, dir);
    }

    /** The sides (north 1, east 2, south 4, west 8) a pane or bars joins. */
    public static int paneSides(BlockPane pane, IBlockAccess world, int x, int y, int z) {
        int out = 0;
        ForgeDirection[] dirs = { ForgeDirection.NORTH, ForgeDirection.EAST, ForgeDirection.SOUTH,
            ForgeDirection.WEST };
        for (int k = 0; k < 4; k++) {
            ForgeDirection d = dirs[k];
            if (pane.canPaneConnectTo(world, x + d.offsetX, y, z + d.offsetZ, d)) {
                out |= 1 << k;
            }
        }
        return out;
    }

    /** 26.3's shape of panes and bars: a post 2 pixels wide, and an arm to each side it joins. */
    public static AxisAlignedBB[] paneBoxes(int sides, int x, int y, int z) {
        double a = 7.0D / 16;
        double b = 9.0D / 16;
        AxisAlignedBB[] out = new AxisAlignedBB[5];
        out[0] = AxisAlignedBB.getBoundingBox(x + a, y, z + a, x + b, y + 1, z + b);
        if ((sides & 1) != 0) {
            out[1] = AxisAlignedBB.getBoundingBox(x + a, y, z, x + b, y + 1, z + a);
        }
        if ((sides & 2) != 0) {
            out[2] = AxisAlignedBB.getBoundingBox(x + b, y, z + a, x + 1, y + 1, z + b);
        }
        if ((sides & 4) != 0) {
            out[3] = AxisAlignedBB.getBoundingBox(x + a, y, z + b, x + b, y + 1, z + 1);
        }
        if ((sides & 8) != 0) {
            out[4] = AxisAlignedBB.getBoundingBox(x, y, z + a, x + a, y + 1, z + b);
        }
        return out;
    }

    /** From the fence to the neighbor at (x, y, z). */
    private static ForgeDirection direction(Block fence, IBlockAccess world, int x, int y, int z) {
        int[] at = AT.get();
        if (at[3] != 0) {
            for (ForgeDirection d : ForgeDirection.VALID_DIRECTIONS) {
                if (at[0] + d.offsetX == x && at[1] + d.offsetY == y && at[2] + d.offsetZ == z) {
                    return d;
                }
            }
        }
        // Not asked by one of the hooked methods: the one fence next to the neighbor
        ForgeDirection found = null;
        for (ForgeDirection d : new ForgeDirection[] { ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST,
            ForgeDirection.EAST }) {
            if (world.getBlock(x - d.offsetX, y, z - d.offsetZ) == fence) {
                if (found != null) {
                    return null;
                }
                found = d;
            }
        }
        return found;
    }

}
