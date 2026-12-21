package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.util.ProblemReporter;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.storage.TagValueInput;

/** BlockEntity shim: what generation writes into a block's entity, kept until the tile is made. */
public class BlockEntity {

    protected final BlockPos worldPosition;
    protected final BlockState blockState;
    private CompoundTag data;

    public BlockEntity(final BlockPos pos, final BlockState blockState) {
        this.worldPosition = pos.immutable();
        this.blockState = blockState;
    }

    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    public BlockState getBlockState() {
        return this.blockState;
    }

    /** 26.3's: the data a structure template has for the block (its loot table, for a container). */
    public final void loadWithComponents(final TagValueInput input) {
        this.data = input.tag().copy();
        this.loadAdditional(input.tag());
    }

    /** The structure template's data of the block (26.3's saved block entity), or null. */
    public CompoundTag data() {
        return this.data;
    }

    protected void loadAdditional(final CompoundTag tag) {}

    public ProblemReporter.PathElement problemPath() {
        return () -> this.worldPosition.toString();
    }

    /** The chunk is not the world's yet: nothing to mark. */
    public void setChanged() {}
}
