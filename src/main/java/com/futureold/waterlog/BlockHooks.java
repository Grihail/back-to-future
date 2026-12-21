package com.futureold.waterlog;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.Fluid;

import com.futureold.FutureOld;


/** Keeps or drops a cell's fluid when its block is set, on the server and predicted on the client. */
public final class BlockHooks {

    private BlockHooks() {}

    /** Result of {@link #beforeSetBlock}: nothing to do afterwards. */
    public static final int KEEP = -1;
    /** Flag: the call is replaced by placing a source of the fluid whose key is in the low bits. */
    public static final int REPLACE = 1 << 16;
    /** Flag: the cell was marked before the block is set (fluid key in the low bits); finished or undone after. */
    public static final int PLACED = 1 << 17;
    /** Flag: a block that cannot hold the fluid replaced a source; the server confirms the empty cell to clients. */
    public static final int NOT_HELD = 1 << 18;

    private static final int KEY_MASK = 0xFFFF;

    /** Called before the block is set. Returns {@link #KEEP} or one of the flags with the fluid key. */
    public static int beforeSetBlock(World world, int x, int y, int z, Block block, int meta) {
        Chunk chunk = WaterlogState.loadedChunk(world, x, z);
        if (chunk == null) {
            return KEEP;
        }
        int key = WaterlogState.key(world, x, y, z);
        Block old = world.getBlock(x, y, z);
        if (key >= 0) {
            if (block == old || block == Blocks.piston_extension) {
                return KEEP;
            }
            Fluid fluid = FluidKeys.fluid(key);
            if (block.getMaterial() == Material.air && fluid != null) {
                change(world, x, y, z, -1, Waterlog.FLAG_SYNC);
                return REPLACE | key;
            }
            if (fluid == null || !Waterloggables.canHold(world, x, y, z, block, meta, fluid)) {
                change(world, x, y, z, -1, Waterlog.FLAG_SYNC);
            }
            return KEEP;
        }
        if (block != old && FluidKeys.isSource(old, world.getBlockMetadata(x, y, z))) {
            Fluid fluid = FluidKeys.fluidOf(old);
            if (fluid != null && Waterloggables.canHold(world, x, y, z, block, meta, fluid)) {
                int newKey = FluidKeys.keyOf(fluid);
                // Marked before the block changes: the neighbours notified by setBlock already see the source
                if (newKey >= 0 && WaterlogState.setKey(world, x, y, z, newKey, 0)) {
                    return PLACED | newKey;
                }
            }
            return world.isRemote ? KEEP : NOT_HELD;
        }
        return KEEP;
    }

    /** The source block that replaces a broken waterlogged block ({@code result}: of {@link #beforeSetBlock}). */
    public static Block replacement(int result) {
        Fluid fluid = FluidKeys.fluid(result & KEY_MASK);
        return fluid == null ? null : FluidKeys.sourceBlockToPlace(fluid);
    }

    /** Called after the block was set (also when setBlock failed), with the result of {@link #beforeSetBlock}. */
    public static void afterSetBlock(World world, int x, int y, int z, Block block, int result, boolean success) {
        if ((result & PLACED) != 0) {
            int key = result & KEY_MASK;
            if (!success || world.getBlock(x, y, z) != block) {
                WaterlogState.setKey(world, x, y, z, -1, 0);
                return;
            }
            if (world.isRemote) {
                FutureOld.proxy.waterlogChanged(world, x, y, z);
            } else {
                Waterlog.sendCell(world, x, y, z, key);
                world.notifyBlocksOfNeighborChange(x, y, z, block);
                Spreader.schedule(world, x, y, z);
            }
        } else if ((result & NOT_HELD) != 0 && success) {
            Waterlog.sendCell(world, x, y, z, -1);
        }
    }

    /** Changes the cell: with flags on the server, only locally on the client. */
    public static boolean change(World world, int x, int y, int z, int key, int serverFlags) {
        if (!world.isRemote) {
            return WaterlogState.setKey(world, x, y, z, key, serverFlags);
        }
        if (!WaterlogState.setKey(world, x, y, z, key, 0)) {
            return false;
        }
        FutureOld.proxy.waterlogChanged(world, x, y, z);
        return true;
    }

    /** A neighbour of (x, y, z) changed: a waterlogged block there may now flow out. */
    public static void onNeighborChange(World world, int x, int y, int z) {
        if (WaterlogConfig.spread && WaterlogState.isWaterlogged(world, x, y, z)) {
            Spreader.schedule(world, x, y, z);
        }
    }
}
