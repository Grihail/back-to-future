package com.futureold.worldgen.world.entity.monster.illager;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of 26.3's Vindicator for mansions; becomes the mod's persistent vindicator with an iron axe. */
public class Vindicator extends Mob {

    public Vindicator(final EntityType<? extends Vindicator> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }
}
