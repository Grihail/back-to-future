package com.futureold.worldgen.world.level.block.entity.vault;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.level.block.VaultBlock;
import com.futureold.worldgen.world.level.block.entity.BlockEntity;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of 26.3's VaultBlockEntity in generation: its template data and whether it is ominous. */
public class VaultBlockEntity extends BlockEntity {

    public VaultBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }

    public boolean ominous() {
        return this.blockState.hasProperty(VaultBlock.OMINOUS) && this.blockState.getValue(VaultBlock.OMINOUS);
    }
}
