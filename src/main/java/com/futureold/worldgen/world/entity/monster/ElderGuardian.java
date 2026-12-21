package com.futureold.worldgen.world.entity.monster;

import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.entity.Mob;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of ElderGuardian: a monument's elder guardian kept as its saved tag. */
public class ElderGuardian extends Mob {

    public ElderGuardian(final EntityType<? extends ElderGuardian> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }

    /** 26.3's: the game's mob is made with full health. */
    public float getMaxHealth() {
        return 80.0F;
    }

    public void heal(final float amount) {}

    public BlockPos blockPosition() {
        return BlockPos.containing(this.getX(), this.getY(), this.getZ());
    }
}
