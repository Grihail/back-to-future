package com.futureold.mixins.early.client.angelica;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.compat.Height;

/**
 * Angelica's F3 "Position" group (2.2.44: PositionEntries$PlayerPosition) shows heights of 26.3 in the world "Default
 * (26.3)", as the player sees and types them (compat/Height.to26): the world stores its overworld 64 higher for other
 * mods. Feet y of "XYZ", y of "Block" and of "Chunk".
 */
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.debug.screen.entries.PositionEntries$PlayerPosition", remap = false)
public abstract class MixinAngelicaDebugPosition {

    private static final String VALUE_D = "Lcom/gtnewhorizons/angelica/api/debug/DebugFact;value(DI)Lcom/gtnewhorizons/angelica/api/debug/DebugFact;";
    private static final String VALUE_I = "Lcom/gtnewhorizons/angelica/api/debug/DebugFact;value(I)Lcom/gtnewhorizons/angelica/api/debug/DebugFact;";

    @ModifyArg(method = "display", at = @At(value = "INVOKE", target = VALUE_D, ordinal = 1), index = 0, require = 0)
    private double futureold$feetY(double y) {
        return y - Height.shift(Minecraft.getMinecraft().theWorld);
    }

    @ModifyArg(method = "display", at = @At(value = "INVOKE", target = VALUE_I, ordinal = 1), index = 0, require = 0)
    private int futureold$blockY(int y) {
        return y - Height.shift(Minecraft.getMinecraft().theWorld);
    }

    @ModifyArg(method = "display", at = @At(value = "INVOKE", target = VALUE_I, ordinal = 4), index = 0, require = 0)
    private int futureold$chunkY(int cy) {
        return cy - (Height.shift(Minecraft.getMinecraft().theWorld) >> 4);
    }
}
