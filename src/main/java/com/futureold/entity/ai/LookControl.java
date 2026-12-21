package com.futureold.entity.ai;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;

/** Turns the head toward the look target for 2 ticks, otherwise back toward the body. */
public class LookControl {

    protected final MobAi ai;
    protected final EntityCreature mob;
    protected float yMaxRotSpeed;
    protected float xMaxRotAngle;
    protected int lookAtCooldown;
    protected double wantedX;
    protected double wantedY;
    protected double wantedZ;

    public LookControl(MobAi ai) {
        this.ai = ai;
        this.mob = ai.mob;
    }

    public void setLookAt(Entity target, float yMaxRotSpeed, float xMaxRotAngle) {
        setLookAt(target.posX, eyeY(target), target.posZ, yMaxRotSpeed, xMaxRotAngle);
    }

    public void setLookAt(double x, double y, double z) {
        setLookAt(x, y, z, this.ai.owner.getHeadRotSpeed(), this.ai.owner.getMaxHeadXRot());
    }

    public void setLookAt(double x, double y, double z, float yMaxRotSpeed, float xMaxRotAngle) {
        this.wantedX = x;
        this.wantedY = y;
        this.wantedZ = z;
        this.yMaxRotSpeed = yMaxRotSpeed;
        this.xMaxRotAngle = xMaxRotAngle;
        this.lookAtCooldown = 2;
    }

    public double getWantedX() {
        return this.wantedX;
    }

    public double getWantedY() {
        return this.wantedY;
    }

    public double getWantedZ() {
        return this.wantedZ;
    }

    /** isLookingAtTarget: asked to look somewhere within the last 2 ticks. */
    public boolean isLookingAtTarget() {
        return this.lookAtCooldown > 0;
    }

    /** An entity's eyes (a server's player stands at its feet). */
    public static double eyeY(Entity e) {
        return e.boundingBox.minY + e.getEyeHeight();
    }

    public void tick() {
        if (resetXRotOnTick()) {
            this.ai.setXRot(0.0F);
        }
        if (this.lookAtCooldown > 0) {
            this.lookAtCooldown--;
            double xd = this.wantedX - this.mob.posX;
            double zd = this.wantedZ - this.mob.posZ;
            if (Math.abs(zd) > 1.0E-5F || Math.abs(xd) > 1.0E-5F) {
                float yRotD = (float) (Math.atan2(zd, xd) * 180.0F / (float) Math.PI) - 90.0F;
                this.mob.rotationYawHead = MobAi.rotateTowards(this.mob.rotationYawHead, yRotD, this.yMaxRotSpeed);
            }
            double yd = this.wantedY - eyeY(this.mob);
            double sd = Math.sqrt(xd * xd + zd * zd);
            if (Math.abs(yd) > 1.0E-5F || Math.abs(sd) > 1.0E-5F) {
                float xRotD = (float) (-(Math.atan2(yd, sd) * 180.0F / (float) Math.PI));
                this.ai.setXRot(MobAi.rotateTowards(this.mob.rotationPitch, xRotD, this.xMaxRotAngle));
            }
        } else {
            this.mob.rotationYawHead = MobAi.rotateTowards(this.mob.rotationYawHead, this.mob.renderYawOffset, 10.0F);
        }
        if (!this.ai.navigation.isDone()) {
            this.mob.rotationYawHead = MobAi
                .rotateIfNecessary(this.mob.rotationYawHead, this.mob.renderYawOffset, this.ai.owner.getMaxHeadYRot());
        }
    }

    protected boolean resetXRotOnTick() {
        return true;
    }

    /** Smooth head turning for swimmers; the body follows the head. */
    public static class SmoothSwimming extends LookControl {

        private final int maxYRotFromCenter;

        public SmoothSwimming(MobAi ai, int maxYRotFromCenter) {
            super(ai);
            this.maxYRotFromCenter = maxYRotFromCenter;
        }

        @Override
        public void tick() {
            if (this.lookAtCooldown > 0) {
                this.lookAtCooldown--;
                double xd = this.wantedX - this.mob.posX;
                double zd = this.wantedZ - this.mob.posZ;
                if (Math.abs(zd) > 1.0E-5F || Math.abs(xd) > 1.0E-5F) {
                    float yRotD = (float) (Math.atan2(zd, xd) * 180.0F / (float) Math.PI) - 90.0F;
                    this.mob.rotationYawHead = MobAi
                        .rotateTowards(this.mob.rotationYawHead, yRotD + 20.0F, this.yMaxRotSpeed);
                }
                double yd = this.wantedY - eyeY(this.mob);
                double sd = Math.sqrt(xd * xd + zd * zd);
                if (Math.abs(yd) > 1.0E-5F || Math.abs(sd) > 1.0E-5F) {
                    float xRotD = (float) (-(Math.atan2(yd, sd) * 180.0F / (float) Math.PI));
                    this.ai.setXRot(MobAi.rotateTowards(this.mob.rotationPitch, xRotD + 10.0F, this.xMaxRotAngle));
                }
            } else {
                if (this.ai.navigation.isDone()) {
                    this.ai.setXRot(MobAi.rotateTowards(this.mob.rotationPitch, 0.0F, 5.0F));
                }
                this.mob.rotationYawHead = MobAi
                    .rotateTowards(this.mob.rotationYawHead, this.mob.renderYawOffset, this.yMaxRotSpeed);
            }
            float headDiffBody = MobAi.wrapDegrees(this.mob.rotationYawHead - this.mob.renderYawOffset);
            if (headDiffBody < -this.maxYRotFromCenter) {
                this.mob.renderYawOffset -= 4.0F;
            } else if (headDiffBody > this.maxYRotFromCenter) {
                this.mob.renderYawOffset += 4.0F;
            }
        }
    }
}
