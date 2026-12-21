package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of 26.3's DecoratedPotBlockEntity at generation: one stack, loot table and sherds. */
public class DecoratedPotBlockEntity extends RandomizableContainerBlockEntity {

    public DecoratedPotBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }
}
