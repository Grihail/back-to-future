package com.futureold.mixins.early.client.angelica;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.compat.Height;

/**
 * Angelica's F3 "Top Section" and "Height" (2.2.44: PositionEntries.heightmap) in heights of 26.3, as
 * MixinAngelicaDebugPosition.
 */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.debug.screen.entries.PositionEntries", remap = false)
public abstract class MixinAngelicaDebugHeightmap {

    private static final String VALUE_I = "Lcom/gtnewhorizons/angelica/api/debug/DebugFact;value(I)Lcom/gtnewhorizons/angelica/api/debug/DebugFact;";

    @ModifyArg(method = "heightmap", at = @At(value = "INVOKE", target = VALUE_I), index = 0, require = 0)
    private static int futureold$y(int y) {
        return y - Height.shift(Minecraft.getMinecraft().theWorld);
    }
}
