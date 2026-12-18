package com.futureold.mixins.early;

import net.minecraft.world.storage.WorldInfo;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** WorldInfo.allowCommands: the world options' Allow Commands (26.4's WorldData.setAllowCommands). */
@Mixin(WorldInfo.class)
public interface AccessorWorldInfo {

    @Accessor("allowCommands")
    void futureold$setAllowCommands(boolean allow);
}
