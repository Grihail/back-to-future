package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.world.level.block.state.BlockState;
import com.futureold.worldgen.world.level.storage.loot.LootTable;

/** Generation shim of a suspicious block's loot table and seed. */
public class BrushableBlockEntity extends BlockEntity {

    private @Nullable ResourceKey<LootTable> lootTable;
    private long lootTableSeed;

    public BrushableBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }

    public void setLootTable(final ResourceKey<LootTable> lootTable, final long seed) {
        this.lootTable = lootTable;
        this.lootTableSeed = seed;
    }

    /** 26.3's tryLoadLootTable. */
    @Override
    protected void loadAdditional(final CompoundTag tag) {
        this.lootTable = tag.read("LootTable", LootTable.KEY_CODEC).orElse(null);
        this.lootTableSeed = tag.getLongOr("LootTableSeed", 0L);
    }

    public @Nullable ResourceKey<LootTable> getLootTable() {
        return this.lootTable;
    }

    public long getLootTableSeed() {
        return this.lootTableSeed;
    }
}
