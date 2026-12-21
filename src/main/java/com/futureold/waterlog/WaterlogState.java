package com.futureold.waterlog;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraftforge.fluids.Fluid;

import com.futureold.FutureOld;
import com.futureold.block.BlockDriedGhast;
import com.futureold.waterlog.data.ChunkMask;

/** The stored state per cell, for the server and the client worlds. */
public final class WaterlogState {

    private WaterlogState() {}

    public static ChunkMask maskOrNull(Chunk chunk) {
        return ((WaterlogChunk) chunk).futureold$wlMaskOrNull();
    }

    /** Loaded chunk at this block, or null; never loads or generates one. */
    public static Chunk loadedChunk(World world, int x, int z) {
        int cx = x >> 4;
        int cz = z >> 4;
        if (!world.getChunkProvider()
            .chunkExists(cx, cz)) {
            return null;
        }
        Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
        return chunk instanceof EmptyChunk ? null : chunk;
    }

    /** The fluid key at the cell, -1 if the cell is not waterlogged or its chunk is not loaded. */
    public static int key(World world, int x, int y, int z) {
        ChunkMask mask;
        if (world.isRemote) {
            // The client keeps one store, the one the renderer reads: chunk objects may be replaced under it
            mask = FutureOld.proxy.waterlogMask(x >> 4, z >> 4, false);
        } else {
            Chunk chunk = loadedChunk(world, x, z);
            mask = chunk == null ? null : maskOrNull(chunk);
        }
        return mask == null ? -1 : mask.get(x, y, z);
    }

    public static boolean isWaterlogged(World world, int x, int y, int z) {
        return key(world, x, y, z) >= 0;
    }

    public static Fluid fluid(World world, int x, int y, int z) {
        return FluidKeys.fluid(key(world, x, y, z));
    }

    /** Sets or clears the state without checks, then syncs; returns whether it changed. Server only. */
    public static boolean setKey(World world, int x, int y, int z, int key, int flags) {
        if (world.isRemote) {
            ChunkMask mask = FutureOld.proxy.waterlogMask(x >> 4, z >> 4, key >= 0);
            return mask != null && mask.set(x, y, z, key);
        }
        Chunk chunk = loadedChunk(world, x, z);
        if (chunk == null) {
            return false;
        }
        ChunkMask mask = key < 0 ? maskOrNull(chunk) : ((WaterlogChunk) chunk).futureold$wlMask();
        if (mask == null || !mask.set(x, y, z, key)) {
            return false;
        }
        chunk.setChunkModified();
        if ((flags & Waterlog.FLAG_SYNC) != 0) {
            Waterlog.sendCell(world, x, y, z, key);
        }
        if ((flags & Waterlog.FLAG_NOTIFY) != 0) {
            Block block = world.getBlock(x, y, z);
            world.notifyBlocksOfNeighborChange(x, y, z, block);
            if (key >= 0) {
                // The block itself too: candles and campfires go out (26.3's placeLiquid)
                world.notifyBlockOfNeighborChange(x, y, z, block);
                if (block instanceof BlockDriedGhast) {
                    BlockDriedGhast.onFilled(world, x, y, z);
                }
                Spreader.schedule(world, x, y, z);
            }
        }
        return true;
    }

    /** See {@link Waterlog#setFluid}. */
    public static boolean setFluid(World world, int x, int y, int z, Fluid fluid, int flags) {
        if (world.isRemote) {
            return false;
        }
        if (fluid == null) {
            return setKey(world, x, y, z, -1, flags);
        }
        if (!Waterloggables.isFluidAllowed(fluid) || loadedChunk(world, x, z) == null) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        if ((flags & Waterlog.FLAG_FORCE) == 0) {
            if (!Waterloggables.canHold(world, x, y, z, block, meta, fluid)) {
                return false;
            }
        } else if (block.getMaterial() == net.minecraft.block.material.Material.air || FluidKeys.isFluidBlock(block)) {
            return false;
        }
        int key = FluidKeys.keyOf(fluid);
        return key >= 0 && setKey(world, x, y, z, key, flags);
    }

    /** World generation: see {@link Waterlog#setWaterlogged(Chunk, int, int, int)}. */
    public static boolean setFluid(Chunk chunk, int x, int y, int z, Fluid fluid) {
        if (fluid == null) {
            ChunkMask mask = maskOrNull(chunk);
            return mask != null && mask.set(x, y, z, -1);
        }
        if (!Waterloggables.isFluidAllowed(fluid)) {
            return false;
        }
        int key = FluidKeys.keyOf(fluid);
        if (key < 0 || !((WaterlogChunk) chunk).futureold$wlMask()
            .set(x, y, z, key)) {
            return false;
        }
        chunk.setChunkModified();
        return true;
    }
}
