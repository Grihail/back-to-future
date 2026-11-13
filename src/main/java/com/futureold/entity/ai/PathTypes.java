package com.futureold.entity.ai;

import net.minecraft.block.Block;
import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBrewingStand;
import net.minecraft.block.BlockCake;
import net.minecraft.block.BlockCauldron;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDragonEgg;
import net.minecraft.block.BlockEnchantmentTable;
import net.minecraft.block.BlockEndPortalFrame;
import net.minecraft.block.BlockEnderChest;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockFire;
import net.minecraft.block.BlockFlowerPot;
import net.minecraft.block.BlockHopper;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.BlockPistonExtension;
import net.minecraft.block.BlockPistonMoving;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockSkull;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.BlockSoulSand;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import com.futureold.block.BlockCampfire;
import com.futureold.block.ModBlocks;
import com.futureold.compat.Waterlog;

/**
 * 26.3's WalkNodeEvaluator.getPathTypeFromState for 1.7.10's blocks and the mod's: what a block is to a path. 26.3
 * asks whether a block is pathfindable on land: not when its collision is a full block, nor for the kinds that say
 * so whatever their shape (beds, chests, slabs, stairs, panes...).
 */
public final class PathTypes {

    private PathTypes() {}

    /** The servers' worlds' caches (26.3's ServerLevel.getPathTypeCache). */
    private static final java.util.Map<World, Cache> CACHES = new java.util.WeakHashMap<>();

    /** What a block is to a path, through the world's cache on the server (PathfindingContext). */
    public static PathType of(World world, int x, int y, int z) {
        if (world.isRemote) {
            return compute(world, x, y, z);
        }
        Cache c = CACHES.get(world);
        if (c == null) {
            c = new Cache();
            CACHES.put(world, c);
        }
        return c.getOrCompute(world, x, y, z);
    }

    /** A block changed (Vibrations' world listener): its cached type goes. */
    public static void invalidate(World world, int x, int y, int z) {
        Cache c = CACHES.get(world);
        if (c != null) {
            c.invalidate(x, y, z);
        }
    }

    /** 26.3's PathTypeCache: 4096 places by hash, a new one taking the place of the old. */
    private static final class Cache {

        private final long[] positions = new long[4096];
        private final PathType[] pathTypes = new PathType[4096];

        private static long key(int x, int y, int z) {
            return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
        }

        /** fastutil's HashCommon.mix. */
        private static int index(long key) {
            long h = key * 0x9E3779B97F4A7C15L;
            h ^= h >>> 32;
            h ^= h >>> 16;
            return (int) h & 4095;
        }

        PathType getOrCompute(World world, int x, int y, int z) {
            long key = key(x, y, z);
            int index = index(key);
            PathType t = this.positions[index] == key ? this.pathTypes[index] : null;
            if (t == null) {
                t = compute(world, x, y, z);
                this.positions[index] = key;
                this.pathTypes[index] = t;
            }
            return t;
        }

        void invalidate(int x, int y, int z) {
            long key = key(x, y, z);
            int index = index(key);
            if (this.positions[index] == key) {
                this.pathTypes[index] = null;
            }
        }
    }

    private static PathType compute(World world, int x, int y, int z) {
        Block b = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if (b.isAir(world, x, y, z)) {
            return PathType.OPEN;
        }
        String id = ModBlocks.idAt(world, x, y, z);
        if (b instanceof BlockTrapDoor || b == Blocks.waterlily || "big_dripleaf".equals(id)) {
            return PathType.TRAPDOOR;
        }
        if ("powder_snow".equals(id)) {
            return PathType.POWDER_SNOW;
        }
        if (b == Blocks.cactus || "sweet_berry_bush".equals(id)) {
            return PathType.DAMAGING;
        }
        if ("honey_block".equals(id)) {
            return PathType.STICKY_HONEY;
        }
        if (b == Blocks.cocoa) {
            return PathType.COCOA;
        }
        if ("wither_rose".equals(id) || "pointed_dripstone".equals(id) || "sulfur_spike".equals(id)) {
            return PathType.DAMAGE_CAUTIOUS;
        }
        if (b.getMaterial() == Material.lava) {
            return PathType.LAVA;
        }
        if (isBurning(world, x, y, z, b, id)) {
            return PathType.FIRE;
        }
        if (b instanceof BlockDoor) {
            int lower = (meta & 8) != 0 ? world.getBlockMetadata(x, y - 1, z) : meta;
            if ((lower & 4) != 0) {
                return PathType.DOOR_OPEN;
            }
            return b.getMaterial() == Material.iron ? PathType.DOOR_IRON_CLOSED : PathType.DOOR_WOOD_CLOSED;
        }
        if (b instanceof BlockRailBase) {
            return PathType.RAIL;
        }
        if (b.getMaterial() == Material.leaves) {
            return PathType.LEAVES;
        }
        if (b instanceof BlockFence || b instanceof BlockWall
            || b instanceof BlockFenceGate && !BlockFenceGate.isFenceGateOpen(meta)) {
            return PathType.FENCE;
        }
        if (!pathfindable(world, x, y, z, b, meta, id)) {
            return PathType.BLOCKED;
        }
        return b.getMaterial() == Material.water || Waterlog.LOADED && Waterlog.isWaterlogged(world, x, y, z)
            ? PathType.WATER
            : PathType.OPEN;
    }

    /** NodeEvaluator.isBurningBlock: fire, lava, magma, a lit campfire, a lava cauldron. */
    public static boolean isBurning(World world, int x, int y, int z, Block b, String id) {
        return b instanceof BlockFire || b.getMaterial() == Material.lava
            || "magma_block".equals(id)
            || BlockCampfire.isLit(world, x, y, z)
            || "lava_cauldron".equals(id);
    }

    /** BlockState.isPathfindable(LAND) of the block at a place. */
    public static boolean pathfindableOnLand(World world, int x, int y, int z) {
        return pathfindable(
            world,
            x,
            y,
            z,
            world.getBlock(x, y, z),
            world.getBlockMetadata(x, y, z),
            ModBlocks.idAt(world, x, y, z));
    }

    /** isPathfindable(LAND): the kinds 26.3 keeps out whatever their shape, else any but a full block. */
    private static boolean pathfindable(World world, int x, int y, int z, Block b, int meta, String id) {
        if (b instanceof BlockSnow) {
            return (meta & 7) + 1 < 5;
        }
        if (b instanceof BlockBed || b instanceof BlockCauldron
            || b instanceof BlockSkull
            || b instanceof BlockAnvil
            || b instanceof BlockBrewingStand
            || b instanceof BlockCake
            || b instanceof BlockChest
            || b instanceof BlockEnderChest
            || b instanceof BlockDragonEgg
            || b instanceof BlockEnchantmentTable
            || b instanceof BlockEndPortalFrame
            || b instanceof BlockFarmland
            || b instanceof BlockFlowerPot
            || b instanceof BlockHopper
            || b instanceof BlockPistonBase
            || b instanceof BlockPistonExtension
            || b instanceof BlockPistonMoving
            || b instanceof BlockSlab
            || b instanceof BlockSoulSand
            || b instanceof BlockStairs
            || b instanceof BlockPane) {
            return false;
        }
        if (id != null && NOT_PATHFINDABLE.contains(ModBlocks.kindAt(world, x, y, z))) {
            return false;
        }
        AxisAlignedBB box = b.getCollisionBoundingBoxFromPool(world, x, y, z);
        return box == null || box.minX > x
            || box.minY > y
            || box.minZ > z
            || box.maxX < x + 1
            || box.maxY < y + 1
            || box.maxZ < z + 1;
    }

    /** The mod's kinds of 26.3's blocks that are never pathfindable on land. */
    private static final java.util.Set<String> NOT_PATHFINDABLE = new java.util.HashSet<>(
        java.util.Arrays.asList(
            "bed",
            "sniffer_egg",
            "lava_cauldron",
            "dragon_head",
            "azalea",
            "bamboo",
            "campfire",
            "chain",
            "copper_chest",
            "composter",
            "grindstone",
            "lantern",
            "path",
            "rod",
            "end_rod",
            "candle_cake",
            "sensor",
            "sea_pickle",
            "item_shelf",
            "shelf",
            "slab",
            "stairs",
            "stonecutter",
            "wall_hanging_sign",
            "pane"));
}
