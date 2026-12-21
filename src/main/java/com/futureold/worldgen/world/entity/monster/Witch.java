package com.futureold.worldgen.world.entity.monster;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of Witch: the swamp hut's witch kept as its saved tag. */
public class Witch extends Mob {

    public Witch(final EntityType<? extends Witch> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }
}
