package com.futureold.mixins.late;

import net.minecraft.client.Minecraft;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

import com.futureold.compat.Height;

/**
 * Xaero's World Map shows 26.3's y, as its minimap (MixinXaeroMinimapCoords): the coordinates under the cursor at the
 * top of the screen ("X: … Y: … Z: …", the append after the second read of mouseBlockPosY in drawScreen) and in the
 * right-click menu (its first String.format, "X: %1$d, Y: %2$d, Z: %3$d"). Only the text: waypoints and the teleport
 * take the stored y (MixinXaeroWaypointTeleport turns it into 26.3's for /tp).
 */
@Pseudo
@Mixin(targets = "xaero.map.gui.GuiMap", remap = false)
public abstract class MixinXaeroWorldMapCoords {

    @ModifyArg(
        method = "func_73863_a",
        slice = @Slice(
            from = @At(
                value = "FIELD",
                target = "Lxaero/map/gui/GuiMap;mouseBlockPosY:I",
                opcode = Opcodes.GETFIELD,
                ordinal = 1)),
        at = @At(value = "INVOKE", target = "Ljava/lang/StringBuilder;append(I)Ljava/lang/StringBuilder;", ordinal = 0),
        require = 0)
    private int futureold$cursorY(int y) {
        return Height.to26(Minecraft.getMinecraft().theWorld, y);
    }

    @ModifyArg(
        method = "getRightClickOptions",
        at = @At(
            value = "INVOKE",
            target = "Ljava/lang/String;format(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;",
            ordinal = 0),
        index = 1,
        require = 0)
    private Object[] futureold$menuY(Object[] args) {
        if (args != null && args.length == 3 && args[1] instanceof Integer y && y != -1) {
            args[1] = Height.to26(Minecraft.getMinecraft().theWorld, y);
        }
        return args;
    }
}
