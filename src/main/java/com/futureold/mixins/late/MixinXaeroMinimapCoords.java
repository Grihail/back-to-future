package com.futureold.mixins.late;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.compat.Height;

/** Xaero's Minimap shows 26.3's y in its coordinates text. */
@Pseudo
@Mixin(targets = "xaero.common.minimap.render.MinimapRenderer", remap = false)
public abstract class MixinXaeroMinimapCoords {

    @ModifyArg(
        method = "renderMinimap",
        at = @At(value = "INVOKE", target = "Ljava/lang/StringBuilder;append(I)Ljava/lang/StringBuilder;", ordinal = 1),
        require = 0)
    private int futureold$lineY(int y) {
        return futureold$to26(y);
    }

    @ModifyArg(
        method = "renderMinimap",
        at = @At(value = "INVOKE", target = "Ljava/lang/StringBuilder;append(I)Ljava/lang/StringBuilder;", ordinal = 3),
        require = 0)
    private int futureold$aloneY(int y) {
        return futureold$to26(y);
    }

    private static int futureold$to26(int y) {
        return Height.to26(Minecraft.getMinecraft().theWorld, y);
    }
}
