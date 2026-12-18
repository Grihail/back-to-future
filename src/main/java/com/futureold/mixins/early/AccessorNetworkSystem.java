package com.futureold.mixins.early;

import java.util.List;

import net.minecraft.network.NetworkSystem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** NetworkSystem.endpoints: the listening channels (ChannelFuture), the LAN one closed by client/LanServer. */
@Mixin(NetworkSystem.class)
public interface AccessorNetworkSystem {

    @Accessor("endpoints")
    List<Object> futureold$endpoints();
}
