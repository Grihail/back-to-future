package com.futureold.client;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraftforge.client.event.FOVUpdateEvent;

import com.futureold.entity.EntityModBoat;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Removes the sprint FOV boost in a boat, where 26.3 does not sprint. */
public final class BoatView {

    @SubscribeEvent
    public void onFov(FOVUpdateEvent event) {
        if (!(event.entity.ridingEntity instanceof EntityModBoat) || !event.entity.isSprinting()) {
            return;
        }
        double walk = event.entity.capabilities.getWalkSpeed();
        double speed = event.entity.getEntityAttribute(SharedMonsterAttributes.movementSpeed)
            .getAttributeValue();
        if (walk <= 0.0D) {
            return;
        }
        double sprinting = (speed / walk + 1.0D) / 2.0D;
        double walking = (speed / 1.3D / walk + 1.0D) / 2.0D;
        event.newfov = (float) (event.newfov * walking / sprinting);
    }

}
