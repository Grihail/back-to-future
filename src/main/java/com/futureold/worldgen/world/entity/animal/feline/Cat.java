package com.futureold.worldgen.world.entity.animal.feline;

import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Generation shim of the swamp hut's cat. */
public class Cat extends Mob {

    public Cat(final EntityType<? extends Cat> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }
}
