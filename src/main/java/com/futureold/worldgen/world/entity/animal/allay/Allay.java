package com.futureold.worldgen.world.entity.animal.allay;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of 26.3's {@code Allay}: a woodland mansion's allay, kept as a tag until the game makes it. */
public class Allay extends Mob {

    public Allay(final EntityType<? extends Allay> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }
}
