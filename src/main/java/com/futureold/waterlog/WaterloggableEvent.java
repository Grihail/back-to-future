package com.futureold.waterlog;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;

import cpw.mods.fml.common.eventhandler.Event;

/** Fired before the game waterlogs a block; DEFAULT keeps the decision, ALLOW or DENY override it. */
@Event.HasResult
public class WaterloggableEvent extends Event {

    public final World world;
    public final int x;
    public final int y;
    public final int z;
    public final Block block;
    public final int meta;
    public final Fluid fluid;
    private final boolean allowedByDefault;

    public WaterloggableEvent(World world, int x, int y, int z, Block block, int meta, Fluid fluid,
        boolean allowedByDefault) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.block = block;
        this.meta = meta;
        this.fluid = fluid;
        this.allowedByDefault = allowedByDefault;
    }

    /** The decision of the config, the registrations and {@link IWaterloggable}. */
    public boolean isAllowedByDefault() {
        return this.allowedByDefault;
    }
}
