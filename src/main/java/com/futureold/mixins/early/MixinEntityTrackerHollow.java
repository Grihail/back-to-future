package com.futureold.mixins.early;

import java.util.Set;

import net.minecraft.entity.EntityTracker;
import net.minecraft.util.IntHashMap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.futureold.WorldHollow;

/** The tracker of an unloaded server world lets go of its entries, each holding an entity ({@link WorldHollow}). */
@Mixin(EntityTracker.class)
public abstract class MixinEntityTrackerHollow implements WorldHollow.Part {

    @Shadow
    private Set trackedEntities;

    @Shadow
    private IntHashMap trackedEntityIDs;

    @Override
    public int futureold$hollow() {
        int n = this.trackedEntities == null ? 0 : this.trackedEntities.size();
        if (this.trackedEntities != null) {
            this.trackedEntities.clear();
        }
        if (this.trackedEntityIDs != null) {
            this.trackedEntityIDs.clearMap();
        }
        return n;
    }
}
