package com.futureold.client;

import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;

/** Where the camera is: ActiveRenderInfo.projectViewFromEntity, or the entity itself when its unproject came out NaN (Angelica's, at some angles looking straight down). */
public final class CameraEye {

    private CameraEye() {}

    public static Vec3 of(EntityLivingBase camera, double partial) {
        Vec3 eye = ActiveRenderInfo.projectViewFromEntity(camera, partial);
        if (finite(eye.xCoord) && finite(eye.yCoord) && finite(eye.zCoord)) {
            return eye;
        }
        return Vec3.createVectorHelper(
            camera.prevPosX + (camera.posX - camera.prevPosX) * partial,
            camera.prevPosY + (camera.posY - camera.prevPosY) * partial,
            camera.prevPosZ + (camera.posZ - camera.prevPosZ) * partial);
    }

    private static boolean finite(double d) {
        return !Double.isNaN(d) && !Double.isInfinite(d);
    }
}
