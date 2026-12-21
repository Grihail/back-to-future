package com.futureold.worldgen.world.entity.vehicle.minecart;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.resources.ResourceKey;
import com.futureold.worldgen.world.entity.Entity;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.level.ServerLevelAccessor;
import com.futureold.worldgen.world.level.storage.loot.LootTable;

/** Shim of MinecartChest in generation: place, loot table and seed. */
public class MinecartChest extends Entity {

    private @Nullable ResourceKey<LootTable> lootTable;
    private long lootTableSeed;

    public MinecartChest(final EntityType<? extends MinecartChest> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }

    /** 26.3's AbstractMinecart.setInitialPos. */
    public void setInitialPos(final double x, final double y, final double z) {
        this.setPos(x, y, z);
    }

    /** 26.3's AbstractMinecartContainer.setLootTable. */
    public void setLootTable(final ResourceKey<LootTable> lootTable, final long seed) {
        this.lootTable = lootTable;
        this.lootTableSeed = seed;
    }

    public @Nullable ResourceKey<LootTable> getContainerLootTable() {
        return this.lootTable;
    }

    public long getContainerLootTableSeed() {
        return this.lootTableSeed;
    }

    /** With 26.3's ContainerEntity.addChestVehicleSaveData: the table and its seed (an empty container saves no items). */
    @Override
    public CompoundTag save() {
        CompoundTag out = super.save();
        if (this.lootTable != null) {
            out.putString("LootTable", this.lootTable.identifier().toString());
            if (this.lootTableSeed != 0L) {
                out.putLong("LootTableSeed", this.lootTableSeed);
            }
        }
        return out;
    }
}
