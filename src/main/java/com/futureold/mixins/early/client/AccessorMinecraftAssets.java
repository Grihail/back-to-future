package com.futureold.mixins.early.client;

import java.io.File;
import java.util.List;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Minecraft.fileAssets and defaultResourcePacks: where the launcher keeps assets, and where the mod's asset pack goes (assets/RemoteAssets). */
@Mixin(Minecraft.class)
public interface AccessorMinecraftAssets {

    @Accessor("fileAssets")
    File futureold$assets();

    @Accessor("defaultResourcePacks")
    List<Object> futureold$defaultPacks();
}
