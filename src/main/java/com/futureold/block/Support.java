package com.futureold.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/** Face support as in 26.3, read from collision boxes: full face, center, or any part. */
public final class Support {

    private static final double EPS = 1.0E-5D;

    private Support() {}

    /** The whole face. */
    public static boolean full(World world, int x, int y, int z, ForgeDirection face) {
        Block b = world.getBlock(x, y, z);
        if (noSupport(b)) {
            return false;
        }
        return b.isSideSolid(world, x, y, z, face) || covers(world, x, y, z, face, 0.0D, 1.0D);
    }

    /** The middle of the face (26.3's canSupportCenter: a column 2 pixels wide). */
    public static boolean center(World world, int x, int y, int z, ForgeDirection face) {
        Block b = world.getBlock(x, y, z);
        if (noSupport(b)) {
            return false;
        }
        return b.isSideSolid(world, x, y, z, face) || covers(world, x, y, z, face, 7.0D / 16, 9.0D / 16);
    }

    /** Leaves hold nothing (26.3's LeavesBlock: an empty support shape, whole as its collision is). */
    private static boolean noSupport(Block b) {
        return b.getMaterial() == net.minecraft.block.material.Material.leaves;
    }

    /** Anything at the face. */
    public static boolean any(World world, int x, int y, int z, ForgeDirection face) {
        Block b = world.getBlock(x, y, z);
        return b.isSideSolid(world, x, y, z, face) || !boxes(world, x, y, z, face).isEmpty();
    }

    /** The collision boxes reaching the plane of the face, in the block's own coordinates (0..1). */
    private static List<AxisAlignedBB> boxes(World world, int x, int y, int z, ForgeDirection face) {
        Block b = world.getBlock(x, y, z);
        // A sliver of the block at the face
        double x0 = face == ForgeDirection.EAST ? 1 - EPS : 0;
        double x1 = face == ForgeDirection.WEST ? EPS : 1;
        double y0 = face == ForgeDirection.UP ? 1 - EPS : 0;
        double y1 = face == ForgeDirection.DOWN ? EPS : 1;
        double z0 = face == ForgeDirection.SOUTH ? 1 - EPS : 0;
        double z1 = face == ForgeDirection.NORTH ? EPS : 1;
        AxisAlignedBB sliver = AxisAlignedBB.getBoundingBox(x + x0, y + y0, z + z0, x + x1, y + y1, z + z1);
        List<AxisAlignedBB> found = new ArrayList<>();
        try {
            b.addCollisionBoxesToList(world, x, y, z, sliver, found, null);
        } catch (RuntimeException e) {
            // A block that wants an entity: no support read from it
            return found;
        }
        List<AxisAlignedBB> out = new ArrayList<>();
        for (AxisAlignedBB bb : found) {
            out.add(bb.getOffsetBoundingBox(-x, -y, -z));
        }
        return out;
    }

    /** The boxes at the face cover the square [lo, hi] of it. */
    private static boolean covers(World world, int x, int y, int z, ForgeDirection face, double lo, double hi) {
        List<AxisAlignedBB> list = boxes(world, x, y, z, face);
        if (list.isEmpty()) {
            return false;
        }
        // The face's own two axes: (u, v) of each box, clipped to the square
        List<double[]> rects = new ArrayList<>();
        List<Double> us = new ArrayList<>();
        List<Double> vs = new ArrayList<>();
        us.add(lo);
        us.add(hi);
        vs.add(lo);
        vs.add(hi);
        for (AxisAlignedBB bb : list) {
            double[] r;
            switch (face) {
                case UP:
                case DOWN:
                    r = new double[] { bb.minX, bb.maxX, bb.minZ, bb.maxZ };
                    break;
                case NORTH:
                case SOUTH:
                    r = new double[] { bb.minX, bb.maxX, bb.minY, bb.maxY };
                    break;
                default:
                    r = new double[] { bb.minZ, bb.maxZ, bb.minY, bb.maxY };
                    break;
            }
            rects.add(r);
            for (int i = 0; i < 2; i++) {
                if (r[i] > lo && r[i] < hi) {
                    us.add(r[i]);
                }
                if (r[2 + i] > lo && r[2 + i] < hi) {
                    vs.add(r[2 + i]);
                }
            }
        }
        java.util.Collections.sort(us);
        java.util.Collections.sort(vs);
        // Every cell of the grid the boxes' edges make is inside one of them
        for (int i = 0; i + 1 < us.size(); i++) {
            double u = (us.get(i) + us.get(i + 1)) / 2;
            if (us.get(i + 1) - us.get(i) < EPS) {
                continue;
            }
            for (int j = 0; j + 1 < vs.size(); j++) {
                if (vs.get(j + 1) - vs.get(j) < EPS) {
                    continue;
                }
                double v = (vs.get(j) + vs.get(j + 1)) / 2;
                boolean in = false;
                for (double[] r : rects) {
                    if (u > r[0] - EPS && u < r[1] + EPS && v > r[2] - EPS && v < r[3] + EPS) {
                        in = true;
                        break;
                    }
                }
                if (!in) {
                    return false;
                }
            }
        }
        return true;
    }

}
