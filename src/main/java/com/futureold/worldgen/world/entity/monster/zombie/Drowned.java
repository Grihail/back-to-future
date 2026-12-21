package com.futureold.worldgen.world.entity.monster.zombie;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of 26.3's Drowned in generation: an ocean ruin drowned the game turns into the mod's. */
public class Drowned extends Mob {

    public Drowned(final EntityType<? extends Drowned> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }
}
