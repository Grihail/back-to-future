package com.futureold.mixins.early;

import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.world.WorldSettings;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The game type forced on joining players (26.4's getForcedGameType) and the commands of all (26.4's guest command
 * access), for the world options (client/LanServer).
 */
@Mixin(ServerConfigurationManager.class)
public interface AccessorServerConfigurationManager {

    @Accessor("gameType")
    WorldSettings.GameType futureold$forcedGameType();

    @Accessor("commandsAllowedForAll")
    boolean futureold$commandsAllowedForAll();
}
