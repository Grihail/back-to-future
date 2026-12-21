package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Shows the portal effect to a player riding a vehicle that stands in a nether portal. */
public class RiddenPortalEffect {

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (player == null || player.worldObj == null) {
            return;
        }
        Entity vehicle = player.ridingEntity;
        if (vehicle instanceof com.futureold.entity.EntityBoatSeat) {
            vehicle = ((com.futureold.entity.EntityBoatSeat) vehicle).vehicle();
        }
        if (vehicle != null && vehicle.ridingEntity == null && inPortal(vehicle)) {
            player.setInPortal();
        }
    }

    /** Entity.doBlockCollisions' cells (its box less 0.001): a nether portal in any. */
    private static boolean inPortal(Entity e) {
        AxisAlignedBB b = e.boundingBox;
        int x0 = MathHelper.floor_double(b.minX + 0.001D), x1 = MathHelper.floor_double(b.maxX - 0.001D);
        int y0 = MathHelper.floor_double(b.minY + 0.001D), y1 = MathHelper.floor_double(b.maxY - 0.001D);
        int z0 = MathHelper.floor_double(b.minZ + 0.001D), z1 = MathHelper.floor_double(b.maxZ - 0.001D);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    if (e.worldObj.getBlock(x, y, z) == Blocks.portal) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
