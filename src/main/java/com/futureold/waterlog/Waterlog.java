package com.futureold.waterlog;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.futureold.network.SignNet;

import cpw.mods.fml.common.FMLCommonHandler;

/** Waterlogging API: a waterlogged block holds a fluid source, kept per cell beside the blocks. */
public final class Waterlog {

    public static final Logger LOG = LogManager.getLogger("futureold-waterlog");

    /** Tell the neighbours (flowing water, hardening lava) and let the fluid spread out of the block. */
    public static final int FLAG_NOTIFY = 1;
    /** Send the change to the players watching the chunk. */
    public static final int FLAG_SYNC = 2;
    /** Without the check whether the block may hold the fluid. */
    public static final int FLAG_FORCE = 4;
    public static final int FLAGS_DEFAULT = FLAG_NOTIFY | FLAG_SYNC;

    private Waterlog() {}

    /** Pre-initialization, the config read. */
    public static void preInit() {
        Waterloggables.configure(WaterlogConfig.blocks, WaterlogConfig.excludedBlocks, WaterlogConfig.fluids);
        Faces.configure(WaterlogConfig.faceOverrides);
        WaterlogEvents events = new WaterlogEvents();
        MinecraftForge.EVENT_BUS.register(events);
        FMLCommonHandler.instance()
            .bus()
            .register(events);
    }

    public static boolean isWaterlogged(World world, int x, int y, int z) {
        return WaterlogState.isWaterlogged(world, x, y, z);
    }

    /** The fluid held by the block there, or null. */
    public static Fluid getFluid(World world, int x, int y, int z) {
        return WaterlogState.fluid(world, x, y, z);
    }

    /** The block there takes water and holds none yet; posts {@link WaterloggableEvent}. */
    public static boolean canWaterlog(World world, int x, int y, int z) {
        return !isWaterlogged(world, x, y, z) && canWaterlog(world, x, y, z, FluidRegistry.WATER);
    }

    /** Whether the block there may hold the fluid; posts {@link WaterloggableEvent}. */
    public static boolean canWaterlog(World world, int x, int y, int z, Fluid fluid) {
        return Waterloggables
            .canHold(world, x, y, z, world.getBlock(x, y, z), world.getBlockMetadata(x, y, z), fluid);
    }

    /** The block with this meta may hold water. */
    public static boolean canHold(Block block, int meta) {
        return Waterloggables.canHold(null, 0, 0, 0, block, meta, FluidRegistry.WATER);
    }

    public static void setWaterlogged(World world, int x, int y, int z) {
        setWaterlogged(world, x, y, z, true);
    }

    /** Puts water in a block, or takes it out (a sponge): the block stays, no water is left behind. Server only. */
    public static boolean setWaterlogged(World world, int x, int y, int z, boolean water) {
        return setFluid(world, x, y, z, water ? FluidRegistry.WATER : null, FLAGS_DEFAULT);
    }

    /** Puts a fluid in the block or takes it out; false if it can't. */
    public static boolean setFluid(World world, int x, int y, int z, Fluid fluid, int flags) {
        return WaterlogState.setFluid(world, x, y, z, fluid, flags);
    }

    /** Waterlogs a block during world generation, without checks or packets. */
    public static void setWaterlogged(Chunk chunk, int x, int y, int z) {
        WaterlogState.setFluid(chunk, x, y, z, FluidRegistry.WATER);
    }

    /** Lets a block (one meta, or -1 for all) hold fluids, as if it were in the config's list. */
    public static void registerWaterloggable(Block block, int meta) {
        Waterloggables.register(block, meta);
    }

    /** As the config's entries: modid:name or modid:name:meta, with *. */
    public static void registerWaterloggable(String pattern) {
        Waterloggables.register(pattern);
    }

    static void sendCell(World world, int x, int y, int z, int key) {
        SignNet.sendWaterlogCell(world, x, y, z, key);
    }
}
