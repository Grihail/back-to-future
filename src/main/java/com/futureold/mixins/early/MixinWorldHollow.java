package com.futureold.mixins.early;

import java.util.List;
import java.util.Set;

import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.futureold.WorldHollow;

/** An unloaded world lets go of its entities, tile entities and listeners ({@link WorldHollow}). */
@Mixin(World.class)
public abstract class MixinWorldHollow implements WorldHollow.Part {

    @Shadow
    public List loadedEntityList;

    @Shadow
    protected List unloadedEntityList;

    @Shadow
    public List loadedTileEntityList;

    @Shadow
    private List addedTileEntityList;

    @Shadow
    private List field_147483_b;

    @Shadow
    public List playerEntities;

    @Shadow
    public List weatherEffects;

    @Shadow
    protected List worldAccesses;

    @Shadow
    protected Set activeChunkSet;

    @Override
    public int futureold$hollow() {
        int entities = this.loadedEntityList == null ? 0 : this.loadedEntityList.size();
        clear(this.loadedEntityList);
        clear(this.unloadedEntityList);
        clear(this.loadedTileEntityList);
        clear(this.addedTileEntityList);
        clear(this.field_147483_b);
        clear(this.playerEntities);
        clear(this.weatherEffects);
        clear(this.worldAccesses);
        if (this.activeChunkSet != null) {
            this.activeChunkSet.clear();
        }
        World self = (World) (Object) this;
        if (self.capturedBlockSnapshots != null) {
            self.capturedBlockSnapshots.clear();
        }
        return entities;
    }

    private static void clear(List list) {
        if (list != null) {
            list.clear();
        }
    }
}
