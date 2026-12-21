package com.futureold.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.futureold.compat.Height;
import com.futureold.waterlog.Waterlog;

/** Mangrove tree grown from a propagule: raised roots, branching trunk, vines and propagules. */
final class MangroveTree extends ModTree {

    private static final int LEAF_RADIUS = 3;
    private static final int FOLIAGE_HEIGHT = 2;
    private static final int LEAF_ATTEMPTS = 70;
    private static final int MAX_ROOT_WIDTH = 8;
    private static final int MAX_ROOT_LENGTH = 15;
    private static final float ROOT_SKEW = 0.2F;

    private final BlockPropagule propagule;
    private final boolean tall;

    private MangroveTree(World world, Random random, BlockPropagule propagule, boolean tall) {
        super(world, random, propagule.spec.tree);
        this.propagule = propagule;
        this.tall = tall;
    }

    /** 26.3's TreeGrower.growTree: the propagule makes way (its water stays), and comes back if the tree fails. */
    static void grow(World world, int x, int y, int z, Random random, BlockPropagule propagule, int meta) {
        boolean water = Waterlog.isWaterlogged(world, x, y, z);
        world.setBlock(x, y, z, water ? Blocks.water : Blocks.air, 0, 4);
        boolean tall = random.nextInt(100) >= 15;
        if (!new MangroveTree(world, random, propagule, tall).place(new Pos(x, y, z))) {
            world.setBlock(x, y, z, propagule, meta, 4);
            if (water) {
                Waterlog.setWaterlogged(world, x, y, z);
            }
        }
    }

    // ------------------------------------------------------------------ the tree (TreeFeature.doPlace)

    private boolean place(Pos origin) {
        int treeHeight = (this.tall ? 4 : 2) + this.random.nextInt(2) + this.random.nextInt((this.tall ? 9 : 4) + 1);
        int offset = this.tall ? 3 + this.random.nextInt(5) : 1 + this.random.nextInt(3);
        Pos trunk = origin.add(0, offset, 0);
        if (origin.y < Height.minY(this.world) + 1 || trunk.y + treeHeight + 1 > Height.maxY(this.world) + 1) {
            return false;
        }
        if (freeHeight(treeHeight, trunk, this.tall ? 3 : 2) < treeHeight) {
            return false;
        }
        if (!placeRoots(origin, trunk)) {
            return false;
        }
        for (Pos attachment : placeTrunk(treeHeight, trunk)) {
            for (int i = 0; i < LEAF_ATTEMPTS; i++) {
                tryLeaf(
                    attachment.add(
                        this.random.nextInt(LEAF_RADIUS) - this.random.nextInt(LEAF_RADIUS),
                        this.random.nextInt(FOLIAGE_HEIGHT) - this.random.nextInt(FOLIAGE_HEIGHT),
                        this.random.nextInt(LEAF_RADIUS) - this.random.nextInt(LEAF_RADIUS)),
                    "mangrove_leaves");
            }
        }
        if (this.logs.isEmpty() && this.leaves.isEmpty()) {
            return false;
        }
        List<Pos> sorted = new ArrayList<>(this.leaves);
        sorted.sort(Comparator.comparingInt(p -> p.y));
        vines(sorted);
        propagules(sorted);
        return true;
    }

    /** The trunk's: also what mangrove logs grow through. */
    private boolean validTrunkPos(Pos p) {
        return validTreePos(p) || in("logs_through", p);
    }

    /** TrunkPlacer.isFree: or a log already. */
    @Override
    boolean isFree(Pos p) {
        return validTrunkPos(p) || at(p).isWood(this.world, p.x, p.y, p.z);
    }

    private boolean canPlaceRoot(Pos p) {
        return validTreePos(p) || in("roots_through", p);
    }

    // ------------------------------------------------------------------ roots (MangroveRootPlacer)

    private boolean placeRoots(Pos origin, Pos trunk) {
        for (int y = origin.y; y < trunk.y; y++) {
            if (!canPlaceRoot(new Pos(origin.x, y, origin.z))) {
                return false;
            }
        }
        List<Pos> roots = new ArrayList<>();
        roots.add(trunk.add(0, -1, 0));
        for (int[] d : HORIZONTAL) {
            Pos side = trunk.add(d[0], 0, d[1]);
            List<Pos> way = new ArrayList<>();
            if (!simulateRoots(side, d, trunk, way, 0)) {
                return false;
            }
            roots.addAll(way);
            roots.add(side);
        }
        for (Pos p : roots) {
            placeRoot(p);
        }
        return true;
    }

    private boolean simulateRoots(Pos pos, int[] dir, Pos origin, List<Pos> way, int layer) {
        if (layer == MAX_ROOT_LENGTH || way.size() > MAX_ROOT_LENGTH) {
            return false;
        }
        for (Pos p : potentialRoots(pos, dir, origin)) {
            if (canPlaceRoot(p)) {
                way.add(p);
                if (!simulateRoots(p, dir, origin, way, layer + 1)) {
                    return false;
                }
            }
        }
        return true;
    }

    private List<Pos> potentialRoots(Pos pos, int[] dir, Pos origin) {
        Pos below = pos.add(0, -1, 0);
        Pos nextTo = pos.add(dir[0], 0, dir[1]);
        int width = pos.manhattan(origin);
        List<Pos> out = new ArrayList<>(2);
        if (width > MAX_ROOT_WIDTH - 3 && width <= MAX_ROOT_WIDTH) {
            out.add(below);
            if (this.random.nextFloat() < ROOT_SKEW) {
                out.add(nextTo.add(0, -1, 0));
            }
        } else if (width > MAX_ROOT_WIDTH || this.random.nextFloat() < ROOT_SKEW) {
            out.add(below);
        } else {
            out.add(this.random.nextBoolean() ? nextTo : below);
        }
        return out;
    }

    /** Muddy roots in mud (or muddy roots), else roots where they may go, moss carpet over half of them. */
    private void placeRoot(Pos p) {
        String id = ModBlocks.idAt(this.world, p.x, p.y, p.z);
        if ("mud".equals(id) || "muddy_mangrove_roots".equals(id)) {
            set(p, ModBlocks.get("muddy_mangrove_roots"), ModBlocks.metaOf("muddy_mangrove_roots"), false);
            return;
        }
        if (!canPlaceRoot(p)) {
            return;
        }
        set(p, ModBlocks.get("mangrove_roots"), ModBlocks.metaOf("mangrove_roots"), anyWater(p));
        Pos above = p.add(0, 1, 0);
        if (this.random.nextFloat() < 0.5F && isAir(above)) {
            set(above, ModBlocks.get("moss_carpet"), ModBlocks.metaOf("moss_carpet"), false);
        }
    }

    // ------------------------------------------------------------------ trunk (UpwardsBranchingTrunkPlacer)

    private boolean placeLog(Pos p) {
        if (!validTrunkPos(p)) {
            return false;
        }
        setLog(p, "mangrove_log", 0);
        return true;
    }

    private List<Pos> placeTrunk(int treeHeight, Pos origin) {
        List<Pos> attachments = new ArrayList<>();
        int maxSteps = this.tall ? 6 : 4;
        for (int h = 0; h < treeHeight; h++) {
            int y = origin.y + h;
            if (placeLog(new Pos(origin.x, y, origin.z)) && h < treeHeight - 1 && this.random.nextFloat() < 0.5F) {
                int[] dir = HORIZONTAL[this.random.nextInt(4)];
                int length = this.random.nextInt(2);
                int start = Math.max(0, length - this.random.nextInt(2) - 1);
                int steps = 1 + this.random.nextInt(maxSteps);
                placeBranch(treeHeight, attachments, origin, y, dir, start, steps);
            }
            if (h == treeHeight - 1) {
                attachments.add(new Pos(origin.x, y + 1, origin.z));
            }
        }
        return attachments;
    }

    private void placeBranch(int treeHeight, List<Pos> attachments, Pos trunk, int y, int[] dir, int start, int steps) {
        int along = y + start;
        int x = trunk.x;
        int z = trunk.z;
        for (int i = start; i < treeHeight && steps > 0; i++, steps--) {
            if (i >= 1) {
                int py = y + i;
                x += dir[0];
                z += dir[1];
                along = py;
                if (placeLog(new Pos(x, py, z))) {
                    along = py + 1;
                }
                attachments.add(new Pos(x, py, z));
            }
        }
        if (along - y > 1) {
            attachments.add(new Pos(x, along, z));
            attachments.add(new Pos(x, along - 2, z));
        }
    }

    // ------------------------------------------------------------------ decorators

    /** LeaveVineDecorator (12.5% a side): vines down from the leaves, up to 5 long; 1.7.10's vine faces by bit. */
    private void vines(List<Pos> sorted) {
// Vine side bits facing the leaf from west, east, north and south
        int[][] sides = { { -1, 0, 8 }, { 1, 0, 2 }, { 0, -1, 1 }, { 0, 1, 4 } };
        for (Pos leaf : sorted) {
            for (int[] s : sides) {
                if (this.random.nextFloat() < 0.125F) {
                    Pos p = leaf.add(s[0], 0, s[1]);
                    if (isAir(p)) {
                        hangVine(p, s[2]);
                    }
                }
            }
        }
    }

    private void hangVine(Pos p, int face) {
        set(p, Blocks.vine, face, false);
        Pos below = p.add(0, -1, 0);
        for (int left = 4; isAir(below) && left > 0; left--) {
            set(below, Blocks.vine, face, false);
            below = below.add(0, -1, 0);
        }
    }

    /** Hangs propagules under random leaves with air below. */
    private void propagules(List<Pos> sorted) {
        List<Pos> shuffled = new ArrayList<>(sorted);
        Collections.shuffle(shuffled, this.random);
        Set<Pos> excluded = new HashSet<>();
        for (Pos leaf : shuffled) {
            Pos p = leaf.add(0, -1, 0);
            if (!excluded.contains(p) && this.random.nextFloat() < 0.14F && isAir(p) && isAir(leaf.add(0, -2, 0))) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        excluded.add(p.add(dx, 0, dz));
                    }
                }
                set(p, this.propagule, this.random.nextInt(5), false);
            }
        }
    }
}
