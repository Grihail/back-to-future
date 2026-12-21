package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of 26.3's BannerBlockEntity: a template banner's data for its tile. */
public class BannerBlockEntity extends BlockEntity {

    public BannerBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }
}
