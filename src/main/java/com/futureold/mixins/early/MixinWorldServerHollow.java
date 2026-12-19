package com.futureold.mixins.early;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.entity.EntityTracker;
import net.minecraft.util.IntHashMap;
import net.minecraft.world.WorldServer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.futureold.WorldHollow;

/** An unloaded server world lets go of its pending ticks, entity ids and tracked entities ({@link WorldHollow}). */
@Mixin(WorldServer.class)
public abstract class MixinWorldServerHollow implements WorldHollow.Server {

    @Shadow
    private Set pendingTickListEntriesHashSet;

    @Shadow
    private TreeSet pendingTickListEntriesTreeSet;

    @Shadow
    private List pendingTickListEntriesThisTick;

    @Shadow
    private IntHashMap entityIdMap;

    @Shadow
    @Final
    private EntityTracker theEntityTracker;

    @Override
    public void futureold$hollowServer() {
        if (this.pendingTickListEntriesHashSet != null) {
            this.pendingTickListEntriesHashSet.clear();
        }
        if (this.pendingTickListEntriesTreeSet != null) {
            this.pendingTickListEntriesTreeSet.clear();
        }
        if (this.pendingTickListEntriesThisTick != null) {
            this.pendingTickListEntriesThisTick.clear();
        }
        if (this.entityIdMap != null) {
            this.entityIdMap.clearMap();
        }
        if ((Object) this.theEntityTracker instanceof WorldHollow.Part tracker) {
            tracker.futureold$hollow();
        }
    }
}
