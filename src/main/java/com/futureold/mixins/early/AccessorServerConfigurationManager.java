package com.futureold.mixins.early;

import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.world.WorldSettings;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The forced game type and guest command access, for the world options. */
@Mixin(ServerConfigurationManager.class)
public interface AccessorServerConfigurationManager {

    @Accessor("gameType")
    WorldSettings.GameType futureold$forcedGameType();

    @Accessor("commandsAllowedForAll")
    boolean futureold$commandsAllowedForAll();
}
