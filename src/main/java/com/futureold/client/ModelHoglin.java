package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.HoglinBase;

/** Hoglin and zoglin model, adult and baby, with the head butt. */
public class ModelHoglin extends ModelBase {

    private static final float DEFAULT_HEAD_X_ROT = 0.87266463F;
    private static final float ATTACK_HEAD_X_ROT_END = (float) (-Math.PI / 9.0D);
    private static final float EAR_Z_ROT = (float) (Math.PI * 2.0D / 9.0D);

    private final boolean baby;
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightEar;
    private final ModelPart leftEar;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;

    public ModelHoglin(boolean baby) {
        this.baby = baby;
        this.textureWidth = baby ? 64 : 128;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (baby) {
            // BabyHoglinModel.createBodyLayer
            this.head = this.root.child(
                "head",
                part().box(0, 0, -5.0F, -2.2605F, -10.547F, 10, 4, 12)
                    .box(44, 29, -7.0F, -4.0981F, -8.4879F, 2, 5, 2)
                    .box(52, 29, 5.0F, -4.0981F, -8.4879F, 2, 5, 2)
                    .pose(0.0F, 13.0F, -7.0F, 0.8727F, 0.0F, 0.0F));
            this.root.child(
                "body",
                part().box(0, 16, -4.0F, -14.0F, -7.0F, 8, 8, 14, 0.02F)
                    .box(24, 39, 0.0F, -18.0F, -8.0F, 0, 6, 11, 0.02F)
                    .pose(0.0F, 24.0F, 0.0F));
            this.rightEar = this.head.child(
                "right_ear",
                part().box(32, 5, -5.1F, -0.5F, -2.0F, 6, 1, 4)
                    .pose(-5.0F, -1.0F, -1.5F, 0.0F, 0.0F, -0.8727F));
            this.leftEar = this.head.child(
                "left_ear",
                part().boxMirrored(32, 0, -0.9F, -0.5F, -2.0F, 6, 1, 4)
                    .pose(5.0F, -1.0F, -1.5F, 0.0F, 0.0F, 0.8727F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().box(0, 47, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                    .pose(-2.5F, 18.0F, 4.5F));
            this.leftHindLeg = this.root.child(
                "left_hind_leg",
                part().box(12, 47, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                    .pose(2.5F, 18.0F, 4.5F));
            this.rightFrontLeg = this.root.child(
                "right_front_leg",
                part().box(0, 38, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                    .pose(-2.5F, 18.0F, -4.5F));
            this.leftFrontLeg = this.root.child(
                "left_front_leg",
                part().box(12, 38, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                    .pose(2.5F, 18.0F, -4.5F));
        } else {
            // HoglinModel.createBodyLayer
            ModelPart body = this.root.child(
                "body",
                part().box(1, 1, -8.0F, -7.0F, -13.0F, 16, 14, 26)
                    .pose(0.0F, 7.0F, 0.0F));
            body.child(
                "mane",
                part().box(90, 33, 0.0F, 0.0F, -9.0F, 0, 10, 19, 0.001F)
                    .pose(0.0F, -14.0F, -7.0F));
            this.head = this.root.child(
                "head",
                part().box(61, 1, -7.0F, -3.0F, -19.0F, 14, 6, 19)
                    .pose(0.0F, 2.0F, -12.0F, DEFAULT_HEAD_X_ROT, 0.0F, 0.0F));
            this.rightEar = this.head.child(
                "right_ear",
                part().box(1, 1, -6.0F, -1.0F, -2.0F, 6, 1, 4)
                    .pose(-6.0F, -2.0F, -3.0F, 0.0F, 0.0F, -EAR_Z_ROT));
            this.leftEar = this.head.child(
                "left_ear",
                part().box(1, 6, 0.0F, -1.0F, -2.0F, 6, 1, 4)
                    .pose(6.0F, -2.0F, -3.0F, 0.0F, 0.0F, EAR_Z_ROT));
            this.head.child(
                "right_horn",
                part().box(10, 13, -1.0F, -11.0F, -1.0F, 2, 11, 2)
                    .pose(-7.0F, 2.0F, -12.0F));
            this.head.child(
                "left_horn",
                part().box(1, 13, -1.0F, -11.0F, -1.0F, 2, 11, 2)
                    .pose(7.0F, 2.0F, -12.0F));
            this.rightFrontLeg = this.root.child(
                "right_front_leg",
                part().box(66, 42, -3.0F, 0.0F, -3.0F, 6, 14, 6)
                    .pose(-4.0F, 10.0F, -8.5F));
            this.leftFrontLeg = this.root.child(
                "left_front_leg",
                part().box(41, 42, -3.0F, 0.0F, -3.0F, 6, 14, 6)
                    .pose(4.0F, 10.0F, -8.5F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().box(21, 45, -2.5F, 0.0F, -2.5F, 5, 11, 5)
                    .pose(-5.0F, 13.0F, 10.0F));
            this.leftHindLeg = this.root.child(
                "left_hind_leg",
                part().box(0, 45, -2.5F, 0.0F, -2.5F, 5, 11, 5)
                    .pose(5.0F, 13.0F, 10.0F));
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** setupAnim. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        float animationSpeed = limbSwingAmount;
        float animationPos = limbSwing;
        // HoglinModel's (the baby's ears too: 26.3 sets them from 2pi/9, not from their 50 degrees of rest)
        this.rightEar.zRot = -EAR_Z_ROT - animationSpeed * MathHelper.sin(animationPos);
        this.leftEar.zRot = EAR_Z_ROT + animationSpeed * MathHelper.sin(animationPos);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        int attackTicks = entity instanceof HoglinBase ? ((HoglinBase) entity).getAttackAnimationRemainingTicks() : 0;
        float headbuttLerpFactor = 1.0F - MathHelper.abs(10 - 2 * attackTicks) / 10.0F;
        animateHeadbutt(headbuttLerpFactor);
        this.rightFrontLeg.xRot = MathHelper.cos(animationPos) * 1.2F * animationSpeed;
        this.leftFrontLeg.xRot = MathHelper.cos(animationPos + (float) Math.PI) * 1.2F * animationSpeed;
        this.rightHindLeg.xRot = this.leftFrontLeg.xRot;
        this.leftHindLeg.xRot = this.rightFrontLeg.xRot;
        this.root.render(scale);
    }

    /** animateHeadbutt: the head from its rest down to the butt's end; a baby's lower as well. */
    private void animateHeadbutt(float headbuttLerpFactor) {
        this.head.xRot = DEFAULT_HEAD_X_ROT + headbuttLerpFactor * (ATTACK_HEAD_X_ROT_END - DEFAULT_HEAD_X_ROT);
        if (this.baby) {
            this.head.y += headbuttLerpFactor * 2.5F;
        }
    }
}
