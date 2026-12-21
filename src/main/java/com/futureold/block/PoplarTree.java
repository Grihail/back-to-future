package com.futureold.block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;

/** Poplar tree as 26.3 places it: tall trunk, rhombus crown and shelf mushrooms. */
final class PoplarTree extends ModTree {

    private static final String LOG = "poplar_log";
    private static final String[] LEAVES = { "red_poplar_leaves", "orange_poplar_leaves", "yellow_poplar_leaves" };
    private static final int TRUNK_ABOVE_BRANCHES = 4;
    private static final float SIDE_HOLE = 0.15F;
    /** BlockPillar's axis bits of a log lying along x and along z. */
    private static final int AXIS_X = 4;
    private static final int AXIS_Z = 8;
    /** The shelf mushroom's facings by meta (north, south, west, east), as HORIZONTAL's indices. */
    private static final int[] SHELF_FACING = { 0, 2, 3, 1 };

    private final String leavesId;

    private PoplarTree(World world, Random random, Map<String, List<String>> tags, String leavesId) {
        super(world, random, tags);
        this.leavesId = leavesId;
    }

    /** The sapling makes way, and comes back if the tree fails (26.3's TreeGrower.growTree). */
    static void grow(World world, int x, int y, int z, Random random, Block sapling, int meta,
        Map<String, List<String>> tags) {
        String leaves = LEAVES[random.nextInt(LEAVES.length)];
        world.setBlock(x, y, z, Blocks.air, 0, 4);
        if (!new PoplarTree(world, random, tags, leaves).place(new Pos(x, y, z))) {
            world.setBlock(x, y, z, sapling, meta, 4);
        }
    }

    // ------------------------------------------------------------------ the tree (TreeFeature.doPlace)

    private boolean place(Pos origin) {
        int treeHeight = 7 + this.random.nextInt(5);
        int foliageHeight = 5 + this.random.nextInt(2);
        // radius: 5 and 6 weighing 5 each, 7 and 8 one each
        int w = this.random.nextInt(12);
        int leafRadius = w < 5 ? 5 : w < 10 ? 6 : w == 10 ? 7 : 8;
        if (origin.y < Height.minY(this.world) + 1 || origin.y + treeHeight + 1 > Height.maxY(this.world) + 1) {
            return false;
        }
        // TwoLayersFeatureSize with its default limit (1)
        if (freeHeight(treeHeight, origin, 1) < treeHeight) {
            return false;
        }
        Pos attachment = placeTrunk(treeHeight, origin);
        foliage(attachment, foliageHeight, leafRadius);
        if (this.logs.isEmpty() && this.leaves.isEmpty()) {
            return false;
        }
        shelfMushrooms();
        return true;
    }

    // ------------------------------------------------------------------ trunk (PoplarTrunkPlacer)

    private void placeLog(Pos p, int axis) {
        if (validTreePos(p)) {
            setLog(p, LOG, axis);
        }
    }

    private static int axisOf(int[] dir) {
        return dir[0] != 0 ? AXIS_X : AXIS_Z;
    }

    private Pos placeTrunk(int treeHeight, Pos origin) {
        placeBelowTrunk(origin.add(0, -1, 0));
        int branchesAt = treeHeight - TRUNK_ABOVE_BRANCHES;
        for (int y = 0; y < treeHeight; y++) {
            Pos log = origin.add(0, y, 0);
            placeLog(log, 0);
            // Direction.allShuffled, its horizontal ones
            List<int[]> dirs = new ArrayList<>(Arrays.asList(HORIZONTAL));
            Collections.shuffle(dirs, this.random);
            if (y == branchesAt - 1) {
                int branches = 1 + this.random.nextInt(4);
                for (int i = 0; i < branches; i++) {
                    int[] d = dirs.get(i);
                    placeLog(log.add(d[0], 0, d[1]), axisOf(d));
                }
            }
        }
        return origin.add(0, branchesAt, 0);
    }

    // ------------------------------------------------------------------ crown (PoplarFoliagePlacer)

    private void foliage(Pos at, int height, int leafRadius) {
        int r = leafRadius - 1;
        boolean flip = this.random.nextBoolean();
        row(at, r - 2, height - 1, height, flip);
        row(at, r - 1, height - 2, height, flip);
        row(at, r - 1, height - 3, height, flip);
        for (int y = height - 4; y >= 1; y--) {
            row(at, r, y, height, flip);
        }
        logsInCrown(at, r, height - 4, height, flip);
        row(at, r - 1, 0, height, flip);
        row(at, Math.max(1, Math.min(2, r - 2)), -1, height, flip);
    }

    private static boolean partial(int height, int y) {
        return height - 1 == y || height - 2 == y;
    }

    /** getCornerBlocksToCutForRhombusShape: two opposite corners cut deeper (which two, by flip). */
    private static int cornerCut(int dx, int dz, int r, boolean partial, boolean flip) {
        boolean small = flip ? dx > 0 && dz > 0 || dz < 0 && dx < 0 : dx > 0 && dz < 0 || dz > 0 && dx < 0;
        return small ? r - 1 : partial ? r + 1 : r;
    }

    private static boolean inRhombus(int r, int adx, int adz, int cut, int extra) {
        return adx + adz <= r * 2 - (cut + extra);
    }

    private boolean skip(int dx, int y, int dz, int r, int height, boolean flip) {
        boolean partial = partial(height, y);
        int cut = cornerCut(dx, dz, r, partial, flip);
        int adx = Math.abs(dx);
        int adz = Math.abs(dz);
        if (partial && (adx == r || adz == r)) {
            return true;
        }
        int extra = this.random.nextFloat() <= SIDE_HOLE ? 1 : 0;
        return !inRhombus(r, adx, adz, cut, extra);
    }

    private void row(Pos at, int r, int y, int height, boolean flip) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!skip(dx, y, dz, r, height, flip)) {
                    tryLeaf(at.add(dx, y, dz), this.leavesId);
                }
            }
        }
    }

    /** Turns the fresh leaves along the crown's axes into logs. */
    private void logsInCrown(Pos at, int r, int y, int height, boolean flip) {
        Block leaves = ModBlocks.get(this.leavesId);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int adx = Math.abs(dx);
                int adz = Math.abs(dz);
                if (inRhombus(r, adx, adz, cornerCut(dx, dz, r, partial(height, y), flip), 2)
                    && (adz == 0 && r - adx >= 4 || adx == 0 && r - adz >= 4)) {
                    Pos p = at.add(dx, y, dz);
                    if (at(p) == leaves && this.world.getBlockMetadata(p.x, p.y, p.z) == CaveBlocks.NATURAL_LEAVES
                        && !Waterlog.isWaterlogged(this.world, p.x, p.y, p.z)) {
                        set(p, ModBlocks.get(LOG), ModBlocks.metaOf(LOG) | (adz == 0 ? AXIS_X : AXIS_Z), false);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ shelf mushrooms (ShelfMushroomDecorator)

    private void shelfMushrooms() {
        if (this.random.nextFloat() >= 0.4F) {
            return;
        }
        List<Pos> logs = new ArrayList<>(this.logs);
        logs.sort(Comparator.comparingInt(p -> p.y));
        if (logs.isEmpty() || logs.get(0).y == logs.get(logs.size() - 1).y) {
            // A fallen log: 26.3's poplars never are one
            return;
        }
        // pickTwoPerpendicularDirections: one, and the one clockwise of it
        int first = this.random.nextInt(4);
        int[] facings = { first, (first + 1) % 4 };
        int base = logs.get(0).y;
        for (Pos log : logs) {
            int dy = log.y - base;
            if (dy < 1 || dy > 4) {
                continue;
            }
            for (int f : facings) {
                if (this.random.nextFloat() <= 0.25F && tryShelf(log, f)) {
                    break;
                }
            }
        }
    }

    private boolean tryShelf(Pos log, int facing) {
        int[] d = HORIZONTAL[facing];
        Pos p = log.add(d[0], 0, d[1]);
        Block shelf = ModBlocks.get("shelf_mushroom");
        if (!at(p).isReplaceable(this.world, p.x, p.y, p.z) || waterNear(p) || at(p.add(0, -1, 0)) == shelf) {
            return false;
        }
        int meta = 0;
        while (SHELF_FACING[meta] != facing) {
            meta++;
        }
        set(p, shelf, meta | this.random.nextInt(2) << 2, false);
        return true;
    }

    /** Context.isWaterOrWaterNearby: water at the place or beside it. */
    private boolean waterNear(Pos p) {
        if (at(p).getMaterial() == Material.water) {
            return true;
        }
        for (int[] d : HORIZONTAL) {
            if (at(p.add(d[0], 0, d[1])).getMaterial() == Material.water) {
                return true;
            }
        }
        return false;
    }
}
