package com.futureold.block;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import com.futureold.waterlog.Waterlog;

/** Shared tree placement for the mod's trees: where they may grow, water kept, leaves and free height. */
abstract class ModTree {

    /** 26.3's Direction.Plane.HORIZONTAL: north, east, south, west. */
    static final int[][] HORIZONTAL = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };

    final World world;
    final Random random;
    /** The tags the growth reads, as references (the sapling's spec). */
    private final Map<String, List<String>> tags;
    final Set<Pos> logs = new LinkedHashSet<>();
    final Set<Pos> leaves = new LinkedHashSet<>();

    ModTree(World world, Random random, Map<String, List<String>> tags) {
        this.world = world;
        this.random = random;
        this.tags = tags;
    }

    Block at(Pos p) {
        return this.world.getBlock(p.x, p.y, p.z);
    }

    boolean isAir(Pos p) {
        return at(p).isAir(this.world, p.x, p.y, p.z);
    }

    boolean in(String tag, Pos p) {
        return ModBlocks.isAnyBlock(this.tags.get(tag), this.world, p.x, p.y, p.z);
    }

    /** TreeFeature.validTreePos: air or replaceable_by_trees (leaves and water among them, of any meta). */
    boolean validTreePos(Pos p) {
        Material m = at(p).getMaterial();
        return isAir(p) || m == Material.leaves || m == Material.water || in("replaceable", p);
    }

    /** TrunkPlacer.isFree: where a log may go, or a log already. */
    boolean isFree(Pos p) {
        return validTreePos(p) || at(p).isWood(this.world, p.x, p.y, p.z);
    }

    /** getMaxFreeTreeHeight with TwoLayersFeatureSize (lower size 0 under limit, upper size 2). */
    int freeHeight(int treeHeight, Pos trunk, int limit) {
        for (int y = 0; y <= treeHeight + 1; y++) {
            int r = y < limit ? 0 : 2;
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

    /** A block of the tree, keeping the water of the place if it holds water. */
    void set(Pos p, Block block, int meta, boolean water) {
        this.world.setBlock(p.x, p.y, p.z, block, meta, 3);
        if (water && !Waterlog.isWaterlogged(this.world, p.x, p.y, p.z)) {
            Waterlog.setWaterlogged(this.world, p.x, p.y, p.z);
        }
    }

    boolean anyWater(Pos p) {
        return Water.has(this.world, p.x, p.y, p.z);
    }

    boolean waterSource(Pos p) {
        return Water.isSource(this.world, p.x, p.y, p.z) || Waterlog.isWaterlogged(this.world, p.x, p.y, p.z);
    }

    /** A log of the mod (its id), with the axis's meta bits (BlockPillar: Y 0, X 4, Z 8). */
    void setLog(Pos p, String id, int axis) {
        set(p, ModBlocks.get(id), ModBlocks.metaOf(id) | axis, false);
        this.logs.add(p);
    }

    /** soil_beneath_tree: dirt under the trunk, unless what is there is cannot_replace_below_tree_trunk. */
    void placeBelowTrunk(Pos p) {
        if (!in("keep_below", p)) {
            set(p, net.minecraft.init.Blocks.dirt, 0, false);
            // TrunkPlacer.placeBelowTrunkBlock sets it as a log of the tree
            this.logs.add(p);
        }
    }

    /** Leaves someone put (vanilla's no-decay bit, the mod's placed meta) are not grown into. */
    private boolean persistentLeaves(Pos p) {
        Block b = at(p);
        if (b.getMaterial() != Material.leaves) {
            return false;
        }
        int meta = this.world.getBlockMetadata(p.x, p.y, p.z);
        return b instanceof BlockLeaves ? (meta & 4) != 0 : meta != CaveBlocks.NATURAL_LEAVES;
    }

    /** FoliagePlacer.tryPlaceLeaf: natural leaves (of the mod's id), in a water source waterlogged. */
    boolean tryLeaf(Pos p, String id) {
        if (persistentLeaves(p) || !validTreePos(p)) {
            return false;
        }
        set(p, ModBlocks.get(id), CaveBlocks.NATURAL_LEAVES, waterSource(p));
        this.leaves.add(p);
        return true;
    }

    /** TreeFeature's decorators: a BeehiveDecorator of the probability. */
    void beehive(float probability) {
        java.util.List<int[]> l = new java.util.ArrayList<>();
        for (Pos p : this.logs) {
            l.add(new int[] { p.x, p.y, p.z });
        }
        java.util.List<int[]> f = new java.util.ArrayList<>();
        for (Pos p : this.leaves) {
            f.add(new int[] { p.x, p.y, p.z });
        }
        BeeNests.decorate(this.world, this.random, l, f, probability);
    }

    /** A place. */
    static final class Pos {

        final int x;
        final int y;
        final int z;

        Pos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Pos add(int dx, int dy, int dz) {
            return new Pos(this.x + dx, this.y + dy, this.z + dz);
        }

        int manhattan(Pos o) {
            return Math.abs(this.x - o.x) + Math.abs(this.y - o.y) + Math.abs(this.z - o.z);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Pos && ((Pos) o).x == this.x && ((Pos) o).y == this.y && ((Pos) o).z == this.z;
        }

        @Override
        public int hashCode() {
            return (this.x * 31 + this.y) * 31 + this.z;
        }
    }
}
