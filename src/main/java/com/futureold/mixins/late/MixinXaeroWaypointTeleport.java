package com.futureold.mixins.late;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.compat.Height;

/** Xaero waypoint teleport sends 26.3's y so the player lands at the right height. */
@Pseudo
@Mixin(targets = "xaero.common.minimap.waypoints.WaypointsManager", remap = false)
public abstract class MixinXaeroWaypointTeleport {

    @ModifyArg(
        method = "teleportToWaypoint(Lxaero/common/minimap/waypoints/Waypoint;Lxaero/common/minimap/waypoints/WaypointWorld;Lnet/minecraft/client/gui/GuiScreen;Z)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/entity/EntityClientPlayerMP;sendChatMessage(Ljava/lang/String;)V",
            remap = true),
        require = 0)
    private String futureold$y26(String command) {
        String[] parts = command.split(" ");
        if (parts.length < 4) {
            return command;
        }
        try {
            int y = Integer.parseInt(parts[parts.length - 2]);
            parts[parts.length - 2] = Integer.toString(Height.to26(Minecraft.getMinecraft().theWorld, y));
        } catch (NumberFormatException e) {
            return command;
        }
        return String.join(" ", parts);
    }
}
