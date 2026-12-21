package com.futureold.entity.ai;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.MathHelper;

/** Body rotation: the body turns with movement, and at rest follows the head after a while. */
public class BodyRotationControl {

    protected final EntityCreature mob;
    private final AiMob owner;
    private int headStableTime;
    private float lastStableYHeadRot;

    public BodyRotationControl(MobAi ai) {
        this.mob = ai.mob;
        this.owner = ai.owner;
    }

    public void clientTick() {
        if (isMoving()) {
            this.mob.renderYawOffset = this.mob.rotationYaw;
            rotateHeadIfNecessary();
            this.lastStableYHeadRot = this.mob.rotationYawHead;
            this.headStableTime = 0;
        } else if (notCarryingMobPassengers()) {
            if (Math.abs(this.mob.rotationYawHead - this.lastStableYHeadRot) > 15.0F) {
                this.headStableTime = 0;
                this.lastStableYHeadRot = this.mob.rotationYawHead;
                rotateBodyIfNecessary();
            } else {
                this.headStableTime++;
                if (this.headStableTime > 10) {
                    rotateHeadTowardsFront();
                }
            }
        }
    }

    private void rotateBodyIfNecessary() {
        this.mob.renderYawOffset = MobAi
            .rotateIfNecessary(this.mob.renderYawOffset, this.mob.rotationYawHead, this.owner.getMaxHeadYRot());
    }

    private void rotateHeadIfNecessary() {
        this.mob.rotationYawHead = MobAi
            .rotateIfNecessary(this.mob.rotationYawHead, this.mob.renderYawOffset, this.owner.getMaxHeadYRot());
    }

    private void rotateHeadTowardsFront() {
        int timeSinceStartingToFaceForward = this.headStableTime - 10;
        float faceForwardFraction = MathHelper.clamp_float(timeSinceStartingToFaceForward / 10.0F, 0.0F, 1.0F);
        float angleRemainingUntilFacingForward = this.owner.getMaxHeadYRot() * (1.0F - faceForwardFraction);
        this.mob.renderYawOffset = MobAi
            .rotateIfNecessary(this.mob.renderYawOffset, this.mob.rotationYawHead, angleRemainingUntilFacingForward);
    }

    private boolean notCarryingMobPassengers() {
        return !(this.mob.riddenByEntity instanceof EntityLiving);
    }

    private boolean isMoving() {
        double xd = this.mob.posX - this.mob.prevPosX;
        double zd = this.mob.posZ - this.mob.prevPosZ;
        return xd * xd + zd * zd > 2.5000003E-7F;
    }
}
