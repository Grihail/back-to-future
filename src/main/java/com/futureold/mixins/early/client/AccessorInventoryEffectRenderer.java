package com.futureold.mixins.early.client;

import net.minecraft.client.renderer.InventoryEffectRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether the screen shows the effect cards (MixinGuiContainer draws them, client/EffectCards). */
@Mixin(InventoryEffectRenderer.class)
public interface AccessorInventoryEffectRenderer {

    @Accessor("field_147045_u")
    boolean futureold$showsEffects();
}
