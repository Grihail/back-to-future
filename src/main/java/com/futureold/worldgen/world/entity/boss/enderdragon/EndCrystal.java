package com.futureold.worldgen.world.entity.boss.enderdragon;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.entity.Entity;
import com.futureold.worldgen.world.entity.EntityType;
import com.futureold.worldgen.world.level.ServerLevelAccessor;

/** Shim of 26.3's EndCrystal in generation, saved so the game makes a 1.7.10 crystal from it. */
public class EndCrystal extends Entity {

    private @Nullable BlockPos beamTarget;
    private boolean showBottom = true;
    private boolean permanentlyInvulnerable;

    public EndCrystal(final EntityType<? extends EndCrystal> type, final ServerLevelAccessor.Level level) {
        super(type, new CompoundTag());
    }

    public void setBeamTarget(final @Nullable BlockPos target) {
        this.beamTarget = target;
    }

    public @Nullable BlockPos getBeamTarget() {
        return this.beamTarget;
    }

    public void setShowBottom(final boolean showBottom) {
        this.showBottom = showBottom;
    }

    public void setPermanentlyInvulnerable(final boolean invulnerable) {
        this.permanentlyInvulnerable = invulnerable;
    }

    /** 26.3's Entity.blockPosition: the block of its feet. */
    public BlockPos blockPosition() {
        return BlockPos.containing(this.getX(), this.getY(), this.getZ());
    }

    /** With 26.3's EndCrystal.addAdditionalSaveData. */
    @Override
    public CompoundTag save() {
        CompoundTag out = super.save();
        if (this.beamTarget != null) {
            out.putIntArray("beam_target", new int[] { this.beamTarget.getX(), this.beamTarget.getY(), this.beamTarget.getZ() });
        }
        out.putBoolean("ShowBottom", this.showBottom);
        if (this.permanentlyInvulnerable) {
            out.putBoolean("Invulnerable", true);
        }
        return out;
    }
}
