package com.futureold.mixins.early.client;

import net.minecraft.client.resources.ResourcePackListEntry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A pack's row of 1.7.10's resource packs screen, read by 26.4's (client/menu/Packs26). */
@Mixin(ResourcePackListEntry.class)
public interface AccessorResourcePackListEntry {

    /** The pack's description. */
    @Invoker(value = "func_148311_a", remap = false)
    String futureold$description();

    /** The pack's name. */
    @Invoker(value = "func_148312_b", remap = false)
    String futureold$name();

    /** Binds the pack's icon. */
    @Invoker(value = "func_148313_c", remap = false)
    void futureold$bindIcon();

    /** Can move: not the default pack. */
    @Invoker(value = "func_148310_d", remap = false)
    boolean futureold$movable();
}
