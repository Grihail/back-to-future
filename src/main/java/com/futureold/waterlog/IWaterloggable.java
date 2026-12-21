package com.futureold.waterlog;

import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;

/** A block that decides itself whether it can hold a fluid, over the config lists. */
public interface IWaterloggable {

    /** True if the block can hold the fluid here; world is null when asked without a position. */
    boolean canBeWaterlogged(World world, int x, int y, int z, int meta, Fluid fluid);
}
