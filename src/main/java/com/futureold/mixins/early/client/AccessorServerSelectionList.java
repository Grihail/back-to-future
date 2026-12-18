package com.futureold.mixins.early.client;

import net.minecraft.client.gui.ServerSelectionList;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The row count of 1.7.10's server list (saved servers, the LAN header, LAN worlds) for 26.4's (Multiplayer26). */
@Mixin(ServerSelectionList.class)
public interface AccessorServerSelectionList {

    @Invoker("getSize")
    int futureold$getSize();
}
