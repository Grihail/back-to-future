package com.futureold.worldgen.world.level;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.entity.Entity;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of LevelWriter: block writes and entities placed by generation. */
public interface LevelWriter {

    boolean setBlock(BlockPos pos, BlockState state, int updateFlags, int updateLimit);

    default boolean setBlock(final BlockPos pos, final BlockState state, final int updateFlags) {
        return this.setBlock(pos, state, updateFlags, 512);
    }

    boolean removeBlock(BlockPos pos, boolean movedByPiston);

    default boolean destroyBlock(final BlockPos pos, final boolean dropResources) {
        return this.destroyBlock(pos, dropResources, null);
    }

    default boolean destroyBlock(final BlockPos pos, final boolean dropResources, final @Nullable Object breaker) {
        return this.destroyBlock(pos, dropResources, breaker, 512);
    }

    boolean destroyBlock(BlockPos pos, boolean dropResources, @Nullable Object breaker, int updateLimit);

    default boolean setBlockAndUpdate(final BlockPos pos, final BlockState state) {
        return this.setBlock(pos, state, 3);
    }

    default boolean addFreshEntity(final Entity entity) {
        return false;
    }
}
