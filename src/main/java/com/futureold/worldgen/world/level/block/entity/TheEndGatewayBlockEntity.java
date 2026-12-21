package com.futureold.worldgen.world.level.block.entity;

import com.futureold.worldgen.annotations.Nullable;
import com.futureold.worldgen.core.BlockPos;
import com.futureold.worldgen.nbt.CompoundTag;
import com.futureold.worldgen.world.level.block.state.BlockState;

/** Shim of TheEndGatewayBlockEntity: a generated gateway's exit. */
public class TheEndGatewayBlockEntity extends BlockEntity {

    private @Nullable BlockPos exitPortal;
    private boolean exactTeleport;

    public TheEndGatewayBlockEntity(final BlockPos pos, final BlockState blockState) {
        super(pos, blockState);
    }

    /** 26.3's. */
    public void setExitPosition(final BlockPos exactPosition, final boolean exact) {
        this.exactTeleport = exact;
        this.exitPortal = exactPosition;
    }

    public @Nullable BlockPos getExitPosition() {
        return this.exitPortal;
    }

    public boolean isExactTeleport() {
        return this.exactTeleport;
    }

    /** The template's data (if any) with the exit. */
    @Override
    public CompoundTag data() {
        CompoundTag base = super.data();
        if (this.exitPortal == null) {
            return base;
        }
        CompoundTag tag = base == null ? new CompoundTag() : base.copy();
        tag.putIntArray("exit_portal", new int[] { this.exitPortal.getX(), this.exitPortal.getY(), this.exitPortal.getZ() });
        if (this.exactTeleport) {
            tag.putBoolean("ExactTeleport", true);
        }
        return tag;
    }
}
