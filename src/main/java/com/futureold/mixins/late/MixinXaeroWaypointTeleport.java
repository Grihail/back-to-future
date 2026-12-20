package com.futureold.mixins.late;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.futureold.compat.Height;

/**
 * Xaero's Minimap teleports to a waypoint (and the World Map to a point of the map, through it) with the command
 * "<tp command> x y z", y the stored one; /tp takes 26.3's y in a world "Default (26.3)" kept at 0…383 (command/Coords),
 * so it gets 26.3's (compat/Height.to26), else the player lands 64 blocks higher. Teleporting is only to waypoints of
 * the world the player is in, whose y the client's world shifts. The method by its descriptor: by name alone Mixin
 * takes the first teleportToWaypoint, the overload without the command.
 */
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
