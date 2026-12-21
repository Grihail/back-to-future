package com.futureold.worldgen.world.entity.monster.illager;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of 26.3's Evoker in generation: a mansion evoker the game turns into the mod's. */
public class Evoker extends Mob {

    public Evoker(final EntityType<? extends Evoker> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }
}
