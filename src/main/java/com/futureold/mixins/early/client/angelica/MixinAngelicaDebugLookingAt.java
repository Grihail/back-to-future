package com.futureold.mixins.early.client.angelica;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.compat.Height;

/**
 * Y of Angelica's F3 "Looking At Block" coordinates (2.2.44: LookingAtBlockEntry) in heights of 26.3, as
 * MixinAngelicaDebugPosition.
 */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.debug.screen.entries.LookingAtBlockEntry", remap = false)
public abstract class MixinAngelicaDebugLookingAt {

    private static final String VALUE_I = "Lcom/gtnewhorizons/angelica/api/debug/DebugFact;value(I)Lcom/gtnewhorizons/angelica/api/debug/DebugFact;";

    @ModifyArg(method = "display", at = @At(value = "INVOKE", target = VALUE_I, ordinal = 1), index = 0, require = 0)
    private int futureold$y(int y) {
        return y - Height.shift(Minecraft.getMinecraft().theWorld);
    }
}
