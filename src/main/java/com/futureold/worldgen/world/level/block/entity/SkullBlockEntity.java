package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of 26.3's SkullBlockEntity: a template head's rotation and kind for its tile. */
public class SkullBlockEntity extends BlockEntity {

    public SkullBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }
}
