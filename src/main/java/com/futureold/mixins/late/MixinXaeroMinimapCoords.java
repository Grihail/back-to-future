package com.futureold.mixins.late;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.compat.Height;

/**
 * Xaero's Minimap's coordinates under the map show 26.3's y, as F3 (client/DebugLines): in a world "Default (26.3)"
 * kept at 0…383 its y is the stored one, 64 above (compat/Height.shift). Only the text: the same local reads the
 * light level of the block at the player, and the waypoints keep the world's y, which they are drawn at. renderMinimap
 * builds the line "x, y, z" (appends 0–2) and, when it is too wide, "y" alone (append 3) above "x, z" (4, 5).
 */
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
