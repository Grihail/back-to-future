package com.futureold.worldgen.world.entity.monster;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of 26.3's Shulker: an End city sentry, kept as its saved tag. */
public class Shulker extends Mob {

    public Shulker(final EntityType<? extends Shulker> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }
}
