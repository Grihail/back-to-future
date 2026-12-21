package com.futureold.waterlog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import com.futureold.waterlog.data.FaceCoverage;
import com.futureold.waterlog.data.FaceRules;

/** Whether fluid passes a block face: config override, else open unless collision covers it. */
public final class Faces {

    public static final int DOWN = 0;
    public static final int UP = 1;
    public static final int NORTH = 2;
    public static final int SOUTH = 3;
    public static final int WEST = 4;
    public static final int EAST = 5;

    public static final int[] DX = { 0, 0, 0, 0, -1, 1 };
    public static final int[] DY = { -1, 1, 0, 0, 0, 0 };
    public static final int[] DZ = { 0, 0, -1, 1, 0, 0 };

    private Faces() {}

    /** The side of (x, y, z) that faces the neighbour (nx, ny, nz), -1 if it is not a direct neighbour. */
    public static int sideTowards(int x, int y, int z, int nx, int ny, int nz) {
        int dx = nx - x;
        int dy = ny - y;
        int dz = nz - z;
        for (int side = 0; side < 6; side++) {
            if (DX[side] == dx && DY[side] == dy && DZ[side] == dz) {
                return side;
            }
        }
        return -1;
    }

    private static volatile FaceRules overrides = FaceRules.parse(Collections.emptyList());

    public static void configure(List<String> entries) {
        FaceRules rules = FaceRules.parse(entries);
        for (String error : rules.errors()) {
            Waterlog.LOG.warn("faceOverrides entry ignored: {}", error);
        }
        overrides = rules;
    }

    public static boolean isOpen(World world, int x, int y, int z, int side) {
        Block block = world.getBlock(x, y, z);
        FaceRules rules = overrides;
        if (!rules.isEmpty()) {
            String id = Block.blockRegistry.getNameForObject(block);
            if (id != null) {
                int colon = id.indexOf(':');
                int open = rules.openFaces(
                    colon >= 0 ? id.substring(0, colon) : "minecraft",
                    id.substring(colon + 1),
                    world.getBlockMetadata(x, y, z));
                if (open != FaceRules.NO_RULE) {
                    return (open & 1 << side) != 0;
                }
            }
        }
        List<AxisAlignedBB> boxes = new ArrayList<>();
        AxisAlignedBB cell = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1);
        try {
            block.addCollisionBoxesToList(world, x, y, z, cell, boxes, null);
        } catch (RuntimeException e) {
            // A block that needs an entity for its collision: treat it as open
            return true;
        }
        if (boxes.isEmpty()) {
            return true;
        }
        List<double[]> local = new ArrayList<>(boxes.size());
        for (AxisAlignedBB b : boxes) {
            local.add(new double[] { b.minX - x, b.minY - y, b.minZ - z, b.maxX - x, b.maxY - y, b.maxZ - z });
        }
        return !FaceCoverage.isFull(local, side);
    }
}
