package com.futureold.worldgen.world.level;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.core.Direction;
import com.futureold.worldgen.util.RandomSource;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.block.Blocks;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of 26.3's LevelAccessor: scheduled ticks run when the chunk loads; no sounds or particles. */
public interface LevelAccessor extends CommonLevelAccessor, ScheduledTickAccess {

    RandomSource getRandom();

    default void updateNeighborsAt(final BlockPos pos, final Block sourceBlock) {}

    /** 26.3's, with NeighborUpdater.executeShapeUpdate inline. */
    default void neighborShapeChanged(
        final Direction direction, final BlockPos pos, final BlockPos neighborPos, final BlockState neighborState, final int updateFlags,
        final int updateLimit
    ) {
        BlockState currentState = this.getBlockState(pos);
        if ((updateFlags & 128) == 0 || !currentState.is(Blocks.REDSTONE_WIRE)) {
            BlockState newState = currentState.updateShape(this, this, pos, direction, neighborPos, neighborState, this.getRandom());
            Block.updateOrDestroy(currentState, newState, this, pos, updateFlags, updateLimit - 1);
        }
    }

    default void levelEvent(final int type, final BlockPos pos, final int data) {}
}
