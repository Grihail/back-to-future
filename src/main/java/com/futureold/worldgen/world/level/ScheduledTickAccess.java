package com.futureold.worldgen.world.level;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.world.level.block.Block;
import com.futureold.worldgen.world.level.material.Fluid;
import com.futureold.worldgen.world.ticks.LevelTickAccess;

/** Shim of 26.3's {@code ScheduledTickAccess}: block or fluid ticks kept until the chunk loads. */
public interface ScheduledTickAccess {

    void scheduleTick(BlockPos pos, Block type, int tickDelay);

    void scheduleTick(BlockPos pos, Fluid type, int tickDelay);

    LevelTickAccess<Block> getBlockTicks();

    LevelTickAccess<Fluid> getFluidTicks();
}
