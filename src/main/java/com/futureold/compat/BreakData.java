package com.futureold.compat;

import net.minecraft.block.Block;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** The data of a block breaking event (2001 and the mod's alike): id and meta, packed as this game reads it. */
public final class BreakData {

    /** Bits of the id: 12 in vanilla, 24 with EndlessIDs' block ids. */
    private static final int BITS = endlessIds() ? 24 : 12;

    private BreakData() {}

    /** Whether EndlessIDs is here and its config lets it widen block ids. */
    private static boolean endlessIds() {
        try {
            return Class.forName("com.falsepattern.endlessids.mixin.helpers.SubChunkBlockHook")
                .isAssignableFrom(ExtendedBlockStorage.class);
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    public static int of(Block block, int meta) {
        return Block.getIdFromBlock(block) | meta << BITS;
    }

    public static Block block(int data) {
        return Block.getBlockById(data & (1 << BITS) - 1);
    }

    public static int meta(int data) {
        return data >>> BITS & 255;
    }
}
