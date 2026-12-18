package com.futureold.mixins.early.client;

import java.util.List;

import net.minecraft.client.renderer.RenderGlobal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How much of the terrain 1.7.10 drew this frame and has left to build, for the world icon (client/menu/WorldIcons). */
@Mixin(RenderGlobal.class)
public interface AccessorRenderGlobalTerrain {

    @Accessor("renderersBeingRendered")
    int futureold$renderersBeingRendered();

    @Accessor("worldRenderersToUpdate")
    List<?> futureold$worldRenderersToUpdate();
}
