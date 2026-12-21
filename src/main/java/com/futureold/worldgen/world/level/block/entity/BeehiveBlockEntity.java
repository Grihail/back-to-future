package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.nbt.ListTag;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of BeehiveBlockEntity: the bees a generated nest starts with. */
public class BeehiveBlockEntity extends BlockEntity {

    private final ListTag stored = new ListTag();

    public BeehiveBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }

    public void storeBee(final Occupant occupant) {
        this.stored.add(occupant.save());
    }

    /** A template's data of the block, if any, with the bees stored. */
    @Override
    public CompoundTag data() {
        CompoundTag data = super.data();
        if (this.stored.isEmpty()) {
            return data;
        }
        CompoundTag out = data == null ? new CompoundTag() : data.copy();
        ListTag bees = out.getListOrEmpty("bees").copy();
        bees.addAll(this.stored.copy());
        out.put("bees", bees);
        return out;
    }

    /** 26.3's Occupant: a bee inside, how long it has been and has to be there. */
    public record Occupant(int ticksInHive, int minTicksInHive) {

        /** A bee with no data but its kind. */
        public static Occupant create(final int ticksInHive) {
            return new Occupant(ticksInHive, 600);
        }

        CompoundTag save() {
            CompoundTag entityData = new CompoundTag();
            entityData.putString("id", "minecraft:bee");
            CompoundTag tag = new CompoundTag();
            tag.put("entity_data", entityData);
            tag.putInt("ticks_in_hive", this.ticksInHive);
            tag.putInt("min_ticks_in_hive", this.minTicksInHive);
            return tag;
        }
    }
}
