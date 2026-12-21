package com.futureold.worldgen.world.level.block.entity;

import java.util.Optional;

import com.futureold.worldgen.annotations.Nullable;

/** Shim of 26.3's BlockEntityType for generation lookups. */
public final class BlockEntityType<T extends BlockEntity> {

    private final Class<T> type;

    BlockEntityType(final Class<T> type) {
        this.type = type;
    }

    /** 26.3's BlockGetter.getBlockEntity(pos, type): the entity if it is of the kind. */
    public Optional<T> of(final @Nullable BlockEntity blockEntity) {
        return this.type.isInstance(blockEntity) ? Optional.of(this.type.cast(blockEntity)) : Optional.empty();
    }
}
