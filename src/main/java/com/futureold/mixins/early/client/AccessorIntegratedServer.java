package com.futureold.mixins.early.client;

import net.minecraft.client.multiplayer.ThreadLanServerPing;
import net.minecraft.server.integrated.IntegratedServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** IntegratedServer.isPublic and lanServerPing: 26.4's publishServer with a port and unpublishServer (LanServer). */
@Mixin(IntegratedServer.class)
public interface AccessorIntegratedServer {

    @Accessor("isPublic")
    void futureold$setPublic(boolean published);

    @Accessor("lanServerPing")
    ThreadLanServerPing futureold$ping();

    @Accessor("lanServerPing")
    void futureold$setPing(ThreadLanServerPing ping);
}
