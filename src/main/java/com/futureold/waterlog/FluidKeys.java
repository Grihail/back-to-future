package com.futureold.waterlog;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockStaticLiquid;
import net.minecraft.block.material.Material;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import com.futureold.waterlog.data.SectionMask;

/** Per-session small keys for fluids (0 is water); saves and packets use fluid names. */
public final class FluidKeys {

    /** Fluid kinds a block can hold: the vanilla water and the Forge "classic" fluids. */
    public enum Kind {
        VANILLA,
        CLASSIC,
        UNSUPPORTED
    }

    private static final Map<String, Integer> BY_NAME = new HashMap<>();
    private static volatile Fluid[] byKey = new Fluid[0];
    private static volatile Block[] blockByKey = new Block[0];

    static {
        keyOf(FluidRegistry.WATER);
    }

    private FluidKeys() {}

    /** The key of the fluid, given out if it has none yet; -1 if all 256 keys are taken. */
    public static synchronized int keyOf(Fluid fluid) {
        Integer known = BY_NAME.get(fluid.getName());
        if (known != null) {
            return known;
        }
        int key = byKey.length;
        if (key > SectionMask.MAX_KEY) {
            return -1;
        }
        Fluid[] fluids = Arrays.copyOf(byKey, key + 1);
        fluids[key] = fluid;
        Block[] blocks = Arrays.copyOf(blockByKey, key + 1);
        blocks[key] = fluid.getBlock();
        BY_NAME.put(fluid.getName(), key);
        byKey = fluids;
        blockByKey = blocks;
        return key;
    }

    /** The key of the fluid with this name, -1 if there is no such fluid. */
    public static int keyOf(String name) {
        Fluid fluid = FluidRegistry.getFluid(name);
        return fluid == null ? -1 : keyOf(fluid);
    }

    public static Fluid fluid(int key) {
        Fluid[] fluids = byKey;
        return key >= 0 && key < fluids.length ? fluids[key] : null;
    }

    /** The block of the fluid with this key (for water: the still water), or null. */
    public static Block block(int key) {
        Block[] blocks = blockByKey;
        return key >= 0 && key < blocks.length ? blocks[key] : null;
    }

    public static Kind kind(Fluid fluid) {
        Block block = fluid == null ? null : fluid.getBlock();
        if (block instanceof BlockLiquid && block.getMaterial() == Material.water) {
            return Kind.VANILLA;
        }
        if (block instanceof BlockFluidClassic) {
            return Kind.CLASSIC;
        }
        return Kind.UNSUPPORTED;
    }

    /** The fluid of a fluid block (still or flowing), or null for other blocks and for lava. */
    public static Fluid fluidOf(Block block) {
        if (block instanceof BlockLiquid) {
            return block.getMaterial() == Material.water ? FluidRegistry.WATER : null;
        }
        if (block instanceof BlockFluidClassic) {
            return ((BlockFluidClassic) block).getFluid();
        }
        return null;
    }

    public static boolean isFluidBlock(Block block) {
        return block instanceof BlockLiquid || block instanceof net.minecraftforge.fluids.IFluidBlock;
    }

    /** Whether the block with this metadata is a source of its fluid (vanilla and classic fluids: meta 0). */
    public static boolean isSource(Block block, int meta) {
        return meta == 0 && (block instanceof BlockLiquid || block instanceof BlockFluidClassic);
    }

    /** The block placed as a new source of the fluid: the flowing one for vanilla liquids, so it spreads. */
    public static Block sourceBlockToPlace(Fluid fluid) {
        Block block = fluid.getBlock();
        if (block instanceof BlockStaticLiquid) {
            Block flowing = Block.getBlockById(Block.getIdFromBlock(block) - 1);
            if (flowing instanceof BlockDynamicLiquid) {
                return flowing;
            }
        }
        return block;
    }
}
