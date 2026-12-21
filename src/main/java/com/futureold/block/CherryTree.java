package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.futureold.compat.Height;

/** Cherry tree grown from a sapling, with branching trunk and hanging leaves. */
final class CherryTree extends ModTree {

    private static final String LOG = "cherry_log";
    private static final String LEAVES = "cherry_leaves";
    private static final int FOLIAGE_HEIGHT = 5;
    private static final int LEAF_RADIUS = 4;
    private static final float CORNER_HOLE = 0.25F;
    private static final float WIDE_BOTTOM_HOLE = 0.25F;
    private static final float HANGING = 0.16666667F;
    private static final float HANGING_EXTENSION = 0.33333334F;
    /** BlockPillar's axis bits of a log lying along x and along z. */
    private static final int AXIS_X = 4;
    private static final int AXIS_Z = 8;

    private CherryTree(World world, Random random, Map<String, List<String>> tags) {
        super(world, random, tags);
    }

    /** The sapling makes way, and comes back if the tree fails (26.3's TreeGrower.growTree). */
    static void grow(World world, int x, int y, int z, Random random, Block sapling, int meta,
        Map<String, List<String>> tags) {
        // TreeGrower: flowers near the sapling choose cherry_bees_005
        boolean flowers = BeeNests.hasFlowers(world, x, y, z);
        world.setBlock(x, y, z, Blocks.air, 0, 4);
        CherryTree tree = new CherryTree(world, random, tags);
        if (!tree.place(new Pos(x, y, z))) {
            world.setBlock(x, y, z, sapling, meta, 4);
        } else if (flowers) {
            tree.beehive(0.05F);
        }
    }

    // ------------------------------------------------------------------ the tree (TreeFeature.doPlace)

    private boolean place(Pos origin) {
        int treeHeight = 7 + this.random.nextInt(2);
        if (origin.y < Height.minY(this.world) + 1 || origin.y + treeHeight + 1 > Height.maxY(this.world) + 1) {
            return false;
        }
        // TwoLayersFeatureSize with its default limit (1)
        if (freeHeight(treeHeight, origin, 1) < treeHeight) {
            return false;
        }
        for (Pos attachment : placeTrunk(treeHeight, origin)) {
            foliage(attachment, origin);
        }
        return !this.logs.isEmpty() || !this.leaves.isEmpty();
    }

    // ------------------------------------------------------------------ trunk (CherryTrunkPlacer)

    private void placeLog(Pos p, int axis) {
        if (validTreePos(p)) {
            setLog(p, LOG, axis);
        }
    }

    private List<Pos> placeTrunk(int treeHeight, Pos origin) {
        placeBelowTrunk(origin.add(0, -1, 0));
        // branch_start_offset_from_top -4..-3; the second's -4..-4, moved past the first's
        int first = Math.max(0, treeHeight - 1 - 4 + this.random.nextInt(2));
        int second = Math.max(0, treeHeight - 1 - 4);
        if (second >= first) {
            second++;
        }
        int branches = 1 + this.random.nextInt(3);
        boolean middle = branches == 3;
        boolean both = branches >= 2;
        int trunkHeight = middle ? treeHeight : both ? Math.max(first, second) + 1 : first + 1;
        for (int y = 0; y < trunkHeight; y++) {
            placeLog(origin.add(0, y, 0), 0);
        }
        List<Pos> attachments = new ArrayList<>();
        if (middle) {
            attachments.add(origin.add(0, trunkHeight, 0));
        }
        int d = this.random.nextInt(4);
        int[] dir = HORIZONTAL[d];
        int axis = dir[0] != 0 ? AXIS_X : AXIS_Z;
        attachments.add(branch(treeHeight, origin, dir, axis, first, first < trunkHeight - 1));
        if (both) {
            int[] opposite = HORIZONTAL[(d + 2) % 4];
            attachments.add(branch(treeHeight, origin, opposite, axis, second, second < trunkHeight - 1));
        }
        return attachments;
    }

    /** generateBranch: out from the trunk, then bending up or down to its end, its crown above the end. */
    private Pos branch(int treeHeight, Pos origin, int[] dir, int axis, int start, boolean middleUp) {
        Pos log = origin.add(0, start, 0);
        int endY = treeHeight - 1 - this.random.nextInt(2);
        boolean away = middleUp || endY < start;
        int distance = 2 + this.random.nextInt(3) + (away ? 1 : 0);
        Pos end = origin.add(dir[0] * distance, endY, dir[1] * distance);
        int steps = away ? 2 : 1;
        for (int i = 0; i < steps; i++) {
            log = log.add(dir[0], 0, dir[1]);
            placeLog(log, axis);
        }
        int vertical = end.y > log.y ? 1 : -1;
        while (true) {
            int left = log.manhattan(end);
            if (left == 0) {
                return end.add(0, 1, 0);
            }
            float chance = (float) Math.abs(end.y - log.y) / left;
            boolean up = this.random.nextFloat() < chance;
            log = up ? log.add(0, vertical, 0) : log.add(dir[0], 0, dir[1]);
            placeLog(log, up ? 0 : axis);
        }
    }

    // ------------------------------------------------------------------ crown (CherryFoliagePlacer)

    private void foliage(Pos at, Pos trunk) {
        int r = LEAF_RADIUS - 1;
        row(at, r - 2, FOLIAGE_HEIGHT - 3);
        row(at, r - 1, FOLIAGE_HEIGHT - 4);
        for (int y = FOLIAGE_HEIGHT - 5; y >= 0; y--) {
            row(at, r, y);
        }
        rowWithHanging(at, r, -1);
        rowWithHanging(at, r - 1, -2);
    }

    /** CherryFoliagePlacer.shouldSkipLocation (dx, dz already their distances). */
    private boolean skip(int dx, int y, int dz, int r) {
        if (y == -1 && (dx == r || dz == r) && this.random.nextFloat() < WIDE_BOTTOM_HOLE) {
            return true;
        }
        boolean corner = dx == r && dz == r;
        if (r > 2) {
            return corner || dx + dz > r * 2 - 2 && this.random.nextFloat() < CORNER_HOLE;
        }
        return corner && this.random.nextFloat() < CORNER_HOLE;
    }

    /** FoliagePlacer.placeLeavesRow. */
    private void row(Pos at, int r, int y) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!skip(Math.abs(dx), y, Math.abs(dz), r)) {
                    tryLeaf(at.add(dx, y, dz), LEAVES);
                }
            }
        }
    }

    /** Places a leaf row with leaves randomly hanging below its edges. */
    private void rowWithHanging(Pos at, int r, int y) {
        row(at, r, y);
        Pos log = at.add(0, -1, 0);
        for (int e = 0; e < 4; e++) {
            int[] along = HORIZONTAL[e];
            // getClockWise: north to east, east to south, south to west, west to north
            int[] toEdge = HORIZONTAL[(e + 1) % 4];
            Pos p = at.add(toEdge[0] * r - along[0] * r, y - 1, toEdge[1] * r - along[1] * r);
            for (int o = -r; o < r; o++) {
                if (this.leaves.contains(p.add(0, 1, 0)) && extension(HANGING, log, p)) {
                    extension(HANGING_EXTENSION, log, p.add(0, -1, 0));
                }
                p = p.add(along[0], 0, along[1]);
            }
        }
    }

    private boolean extension(float chance, Pos log, Pos p) {
        if (p.manhattan(log) >= 7 || this.random.nextFloat() > chance) {
            return false;
        }
        return tryLeaf(p, LEAVES);
    }
}
