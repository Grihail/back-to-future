package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Furnace block entity shim: keeps the template's data for the tile. */
public class FurnaceBlockEntity extends BlockEntity {

    public FurnaceBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }
}
