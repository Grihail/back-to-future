package com.futureold.worldgen.world.level.storage;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.util.ProblemReporter;

/** Shim of TagValueInput: just the saved tag. */
public final class TagValueInput {

    private final CompoundTag tag;

    private TagValueInput(final CompoundTag tag) {
        this.tag = tag;
    }

    public static TagValueInput create(final ProblemReporter problemReporter, final CompoundTag tag) {
        return new TagValueInput(tag);
    }

    public CompoundTag tag() {
        return this.tag;
    }
}
