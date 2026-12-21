package com.futureold.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.futureold.compat.Height;

/** Pale oak grown from four saplings: a 2x2 dark oak trunk with branches and a flat crown. */
final class PaleOakTree extends ModTree {

    private static final String LOG = "pale_oak_log";
    private static final String LEAVES = "pale_oak_leaves";

    private PaleOakTree(World world, Random random, Map<String, List<String>> tags) {
        super(world, random, tags);
    }

    /** Grows the tree from a 2x2 of saplings, putting them back if it fails. */
    static void grow(World world, int x, int y, int z, Random random, Block sapling, Map<String, List<String>> tags) {
        int[] corner = square(world, x, y, z, sapling);
        if (corner == null) {
            return;
        }
        int[][] places = { { 0, 0 }, { 1, 0 }, { 0, 1 }, { 1, 1 } };
        int[] metas = new int[4];
        for (int i = 0; i < 4; i++) {
            metas[i] = world.getBlockMetadata(corner[0] + places[i][0], y, corner[1] + places[i][1]);
            world.setBlock(corner[0] + places[i][0], y, corner[1] + places[i][1], Blocks.air, 0, 4);
        }
        if (!new PaleOakTree(world, random, tags).place(new Pos(corner[0], y, corner[1]))) {
            for (int i = 0; i < 4; i++) {
                world.setBlock(corner[0] + places[i][0], y, corner[1] + places[i][1], sapling, metas[i], 4);
            }
        }
    }

    /** findTwoByTwoSaplingPos: the north-west corner of a square of these saplings holding (x, z), or null. */
    static int[] square(World world, int x, int y, int z, Block sapling) {
        for (int dx = 0; dx >= -1; dx--) {
            for (int dz = 0; dz >= -1; dz--) {
                int cx = x + dx;
                int cz = z + dz;
                if (world.getBlock(cx, y, cz) == sapling && world.getBlock(cx + 1, y, cz) == sapling
                    && world.getBlock(cx, y, cz + 1) == sapling
                    && world.getBlock(cx + 1, y, cz + 1) == sapling) {
                    return new int[] { cx, cz };
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ the tree (TreeFeature.doPlace)

    private boolean place(Pos origin) {
        int treeHeight = 6 + this.random.nextInt(3) + this.random.nextInt(2);
        if (origin.y < Height.minY(this.world) + 1 || origin.y + treeHeight + 1 > Height.maxY(this.world) + 1) {
            return false;
        }
        if (freeHeight(treeHeight, origin) < treeHeight) {
            return false;
        }
        for (Attachment a : placeTrunk(treeHeight, origin)) {
            foliage(a);
        }
        return !this.logs.isEmpty() || !this.leaves.isEmpty();
    }

    /** getMaxFreeTreeHeight with ThreeLayersFeatureSize (limit 1, upper limit 1; sizes 0, 1, upper 2). */
    private int freeHeight(int treeHeight, Pos trunk) {
        for (int y = 0; y <= treeHeight + 1; y++) {
            int r = y < 1 ? 0 : y >= treeHeight - 1 ? 2 : 1;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (!isFree(trunk.add(x, y, z))) {
                        return y - 2;
                    }
                }
            }
        }
        return treeHeight;
    }

    // ------------------------------------------------------------------ trunk (DarkOakTrunkPlacer)

    private void placeLog(Pos p) {
        if (validTreePos(p)) {
            setLog(p, LOG, 0);
        }
    }

    /** TreeFeature.isAirOrLeaves. */
    private boolean airOrLeaves(Pos p) {
        return isAir(p) || at(p).getMaterial() == Material.leaves;
    }

    private List<Attachment> placeTrunk(int treeHeight, Pos origin) {
        Pos below = origin.add(0, -1, 0);
        placeBelowTrunk(below);
        placeBelowTrunk(below.add(1, 0, 0));
        placeBelowTrunk(below.add(0, 0, 1));
        placeBelowTrunk(below.add(1, 0, 1));
        int[] lean = HORIZONTAL[this.random.nextInt(4)];
        int leanHeight = treeHeight - this.random.nextInt(4);
        int leanSteps = 2 - this.random.nextInt(3);
        int tx = origin.x;
        int tz = origin.z;
        int ey = origin.y + treeHeight - 1;
        for (int dy = 0; dy < treeHeight; dy++) {
            if (dy >= leanHeight && leanSteps > 0) {
                tx += lean[0];
                tz += lean[1];
                leanSteps--;
            }
            Pos p = new Pos(tx, origin.y + dy, tz);
            if (airOrLeaves(p)) {
                placeLog(p);
                placeLog(p.add(1, 0, 0));
                placeLog(p.add(0, 0, 1));
                placeLog(p.add(1, 0, 1));
            }
        }
        List<Attachment> attachments = new ArrayList<>();
        attachments.add(new Attachment(new Pos(tx, ey, tz), true));
        for (int ox = -1; ox <= 2; ox++) {
            for (int oz = -1; oz <= 2; oz++) {
                if ((ox < 0 || ox > 1 || oz < 0 || oz > 1) && this.random.nextInt(3) <= 0) {
                    int length = this.random.nextInt(3) + 2;
                    for (int by = 0; by < length; by++) {
                        placeLog(new Pos(origin.x + ox, ey - by - 1, origin.z + oz));
                    }
                    attachments.add(new Attachment(new Pos(origin.x + ox, ey, origin.z + oz), false));
                }
            }
        }
        return attachments;
    }

    // ------------------------------------------------------------------ crown (DarkOakFoliagePlacer, radius 0)

    private void foliage(Attachment a) {
        if (a.wide) {
            row(a.pos, 2, -1, true);
            row(a.pos, 3, 0, true);
            row(a.pos, 2, 1, true);
            if (this.random.nextBoolean()) {
                row(a.pos, 0, 2, true);
            }
        } else {
            row(a.pos, 2, -1, false);
            row(a.pos, 1, 0, false);
        }
    }

    /** FoliagePlacer.placeLeavesRow: over a 2x2 trunk one wider to the east and south. */
    private void row(Pos at, int r, int y, boolean wide) {
        int extra = wide ? 1 : 0;
        for (int dx = -r; dx <= r + extra; dx++) {
            for (int dz = -r; dz <= r + extra; dz++) {
                if (!skipSigned(dx, y, dz, r, wide)) {
                    tryLeaf(at.add(dx, y, dz), LEAVES);
                }
            }
        }
    }

    /** DarkOakFoliagePlacer.shouldSkipLocationSigned: the wide middle layer's corners cut, else as FoliagePlacer's. */
    private boolean skipSigned(int dx, int y, int dz, int r, boolean wide) {
        if (y == 0 && wide && (dx == -r || dx >= r) && (dz == -r || dz >= r)) {
            return true;
        }
        int mx = wide ? Math.min(Math.abs(dx), Math.abs(dx - 1)) : Math.abs(dx);
        int mz = wide ? Math.min(Math.abs(dz), Math.abs(dz - 1)) : Math.abs(dz);
        return skip(mx, y, mz, r, wide);
    }

    private static boolean skip(int dx, int y, int dz, int r, boolean wide) {
        if (y == -1 && !wide) {
            return dx == r && dz == r;
        }
        return y == 1 && dx + dz > r * 2 - 2;
    }

    /** A FoliageAttachment: where a crown goes, over the 2x2 trunk (wide) or over a branch. */
    private static final class Attachment {

        final Pos pos;
        final boolean wide;

        Attachment(Pos pos, boolean wide) {
            this.pos = pos;
            this.wide = wide;
        }
    }
}
