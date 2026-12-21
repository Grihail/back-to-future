package com.futureold.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.AxisAlignedBB;

import com.futureold.entity.EntityModBoat;

/** Culls entities like 26.3: half a block of margin, plus lead holders and boat riders. */
public final class RenderCulling {

    private RenderCulling() {}

    /** The camera of the entities being drawn (RenderGlobal.renderEntities). */
    public static ICamera camera;

    /** The boxes that put the entity in view besides its own (none: null). */
    public static List<AxisAlignedBB> boxes(Entity e) {
        if (e instanceof com.futureold.entity.EntityArmorStand) {
            // Its arms in a pose and what they hold reach out of its thin box (a trident a block and more)
            List<AxisAlignedBB> out = new ArrayList<>(1);
            out.add(e.boundingBox.expand(1.75D, 1.0D, 1.75D));
            return out;
        }
        Entity holder = e instanceof EntityModBoat ? ((EntityModBoat) e).leashHolder()
            : e instanceof EntityLiving ? ((EntityLiving) e).getLeashedToEntity() : null;
        boolean boat = e instanceof EntityModBoat;
        if (holder == null && !boat) {
            return null;
        }
        List<AxisAlignedBB> out = new ArrayList<>(3);
        AxisAlignedBB own = e.boundingBox.expand(0.5D, 0.5D, 0.5D);
        if (boat) {
            for (Entity rider : ((EntityModBoat) e).passengers()) {
                if (rider != null) {
                    own = own.func_111270_a(rider.boundingBox);
                }
            }
        }
        out.add(own);
        if (holder != null) {
            out.add(holder.boundingBox);
            out.add(own.func_111270_a(holder.boundingBox));
        }
        return out;
    }

    /** Whether one of those boxes is in the camera's view. */
    public static boolean inView(Entity e, ICamera camera) {
        if (camera == null) {
            return false;
        }
        List<AxisAlignedBB> boxes = boxes(e);
        if (boxes == null) {
            return false;
        }
        for (AxisAlignedBB b : boxes) {
            if (camera.isBoundingBoxInFrustum(b)) {
                return true;
            }
        }
        return false;
    }
}
