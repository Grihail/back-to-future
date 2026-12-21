package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityPanda;

/** Panda and baby panda model with their sneeze, sit, roll and unhappy poses. */
public class ModelPanda extends ModelBase {

    private final boolean baby;
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    /** The frame's partial tick, set by the renderer. */
    float partialTicks;

    public ModelPanda(boolean baby) {
        this.baby = baby;
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (baby) {
            createBabyLayer();
        } else {
            createAdultLayer();
        }
        this.head = this.root.getChild("head");
        this.body = this.root.getChild("body");
        this.rightHindLeg = this.root.getChild("right_hind_leg");
        this.leftHindLeg = this.root.getChild("left_hind_leg");
        this.rightFrontLeg = this.root.getChild("right_front_leg");
        this.leftFrontLeg = this.root.getChild("left_front_leg");
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** PandaModel.createBodyLayer. */
    private void createAdultLayer() {
        this.root.child(
            "head",
            part().box(0, 6, -6.5F, -5.0F, -4.0F, 13, 10, 9)
                .box(45, 16, -3.5F, 0.0F, -6.0F, 7, 5, 2)
                .box(52, 25, 3.5F, -8.0F, -1.0F, 5, 4, 1)
                .box(52, 25, -8.5F, -8.0F, -1.0F, 5, 4, 1)
                .pose(0.0F, 11.5F, -17.0F));
        this.root.child(
            "body",
            part().box(0, 25, -9.5F, -13.0F, -6.5F, 19, 26, 13)
                .pose(0.0F, 10.0F, 0.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        this.root.child(
            "right_hind_leg",
            part().box(40, 0, -3.0F, 0.0F, -3.0F, 6, 9, 6)
                .pose(-5.5F, 15.0F, 9.0F));
        this.root.child(
            "left_hind_leg",
            part().box(40, 0, -3.0F, 0.0F, -3.0F, 6, 9, 6)
                .pose(5.5F, 15.0F, 9.0F));
        this.root.child(
            "right_front_leg",
            part().box(40, 0, -3.0F, 0.0F, -3.0F, 6, 9, 6)
                .pose(-5.5F, 15.0F, -9.0F));
        this.root.child(
            "left_front_leg",
            part().box(40, 0, -3.0F, 0.0F, -3.0F, 6, 9, 6)
                .pose(5.5F, 15.0F, -9.0F));
    }

    /** BabyPandaModel.createBodyLayer. */
    private void createBabyLayer() {
        this.root.child(
            "body",
            part().box(0, 11, -4.5F, -3.5F, -5.5F, 9, 7, 11)
                .pose(0.0F, 18.5F, 2.5F));
        this.root.child(
            "head",
            part().box(0, 0, -3.5F, -3.0F, -5.0F, 7, 6, 5)
                .box(24, 6, -2.0F, 1.0F, -6.0F, 4, 2, 1)
                .box(24, 0, -4.5F, -4.0F, -3.5F, 3, 3, 1)
                .box(33, 0, 1.5F, -4.0F, -3.5F, 3, 3, 1)
                .pose(0.0F, 19.0F, -3.0F));
        this.root.child(
            "right_hind_leg",
            part().box(0, 34, -1.5F, 0.0F, -1.5F, 3, 2, 3)
                .pose(-3.0F, 22.0F, 6.5F));
        this.root.child(
            "left_hind_leg",
            part().box(12, 34, -1.5F, 0.0F, -1.5F, 3, 2, 3)
                .pose(3.0F, 22.0F, 6.5F));
        this.root.child(
            "right_front_leg",
            part().box(0, 29, -1.5F, 0.0F, -1.5F, 3, 2, 3)
                .pose(-3.0F, 22.0F, -1.5F));
        this.root.child(
            "left_front_leg",
            part().box(12, 29, -1.5F, 0.0F, -1.5F, 3, 2, 3)
                .pose(3.0F, 22.0F, -1.5F));
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        setupAnim((EntityPanda) entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
        this.root.render(scale);
    }

    /** QuadrupedModel.setupAnim, then PandaModel's. */
    private void setupAnim(EntityPanda panda, float walkPos, float walkSpeed, float ageInTicks, float yRot,
        float xRot) {
        this.head.xRot = xRot * (float) (Math.PI / 180.0D);
        this.head.yRot = yRot * (float) (Math.PI / 180.0D);
        this.rightHindLeg.xRot = MathHelper.cos(walkPos * 0.6662F) * 1.4F * walkSpeed;
        this.leftHindLeg.xRot = MathHelper.cos(walkPos * 0.6662F + (float) Math.PI) * 1.4F * walkSpeed;
        this.rightFrontLeg.xRot = MathHelper.cos(walkPos * 0.6662F + (float) Math.PI) * 1.4F * walkSpeed;
        this.leftFrontLeg.xRot = MathHelper.cos(walkPos * 0.6662F) * 1.4F * walkSpeed;
        float a = this.partialTicks;
        if (panda.getUnhappyCounter() > 0) {
            this.head.yRot = 0.35F * MathHelper.sin(0.6F * ageInTicks);
            this.head.zRot = 0.35F * MathHelper.sin(0.6F * ageInTicks);
            this.rightFrontLeg.xRot = -0.75F * MathHelper.sin(0.3F * ageInTicks);
            this.leftFrontLeg.xRot = 0.75F * MathHelper.sin(0.3F * ageInTicks);
        } else {
            this.head.zRot = 0.0F;
        }
        if (panda.isSneezing()) {
            int sneezeTime = panda.getSneezeCounter();
            if (sneezeTime < 15) {
                this.head.xRot = (float) (-Math.PI / 4) * sneezeTime / 14.0F;
            } else if (sneezeTime < 20) {
                // (sneezeTime - 15) / 5, an int's division as 26.3's
                float internalSneezePos = (sneezeTime - 15) / 5;
                this.head.xRot = (float) (-Math.PI / 4) + (float) (Math.PI / 4) * internalSneezePos;
            }
        }
        float sitAmount = panda.getSitAmount(a);
        if (sitAmount > 0.0F) {
            animateSitting(sitAmount);
            if (panda.isEating()) {
                this.head.xRot = (float) (Math.PI / 2) + 0.2F * MathHelper.sin(ageInTicks * 0.6F);
                this.rightFrontLeg.xRot = -0.4F - 0.2F * MathHelper.sin(ageInTicks * 0.6F);
                this.leftFrontLeg.xRot = -0.4F - 0.2F * MathHelper.sin(ageInTicks * 0.6F);
            }
            if (panda.isScared()) {
                this.head.xRot = 2.1707964F;
                this.rightFrontLeg.xRot = -0.9F;
                this.leftFrontLeg.xRot = -0.9F;
            }
        } else {
            this.rightHindLeg.zRot = 0.0F;
            this.leftHindLeg.zRot = 0.0F;
            this.rightFrontLeg.zRot = 0.0F;
            this.leftFrontLeg.zRot = 0.0F;
        }
        float lieOnBackAmount = panda.getLieOnBackAmount(a);
        if (lieOnBackAmount > 0.0F) {
            this.rightHindLeg.xRot = -0.6F * MathHelper.sin(ageInTicks * 0.15F);
            this.leftHindLeg.xRot = 0.6F * MathHelper.sin(ageInTicks * 0.15F);
            this.rightFrontLeg.xRot = 0.3F * MathHelper.sin(ageInTicks * 0.25F);
            this.leftFrontLeg.xRot = -0.3F * MathHelper.sin(ageInTicks * 0.25F);
            this.head.xRot = rotLerpRad(lieOnBackAmount, this.head.xRot, (float) (Math.PI / 2));
        }
        float rollAmount = panda.isChild() ? 0.0F : panda.getRollAmount(a);
        if (rollAmount > 0.0F) {
            this.head.xRot = rotLerpRad(rollAmount, this.head.xRot, 2.0561945F);
            this.rightHindLeg.xRot = -0.5F * MathHelper.sin(ageInTicks * 0.5F);
            this.leftHindLeg.xRot = 0.5F * MathHelper.sin(ageInTicks * 0.5F);
            this.rightFrontLeg.xRot = 0.5F * MathHelper.sin(ageInTicks * 0.5F);
            this.leftFrontLeg.xRot = -0.5F * MathHelper.sin(ageInTicks * 0.5F);
        }
    }

    /** animateSitting: PandaModel's, or BabyPandaModel's (the body only tilting, all drawn in). */
    private void animateSitting(float sitAmount) {
        if (this.baby) {
            this.body.xRot = rotLerpRad(sitAmount, this.body.xRot, (float) (Math.PI / 18));
            this.body.z = lerp(sitAmount, this.body.z, -1.5F);
            this.head.z = lerp(sitAmount, this.head.z, -11.5F);
            this.head.y = lerp(sitAmount, this.head.y, 17.5F);
            this.rightFrontLeg.z = lerp(sitAmount, this.rightFrontLeg.z, -5.0F);
            this.leftFrontLeg.z = lerp(sitAmount, this.leftFrontLeg.z, -5.0F);
            this.rightHindLeg.z = lerp(sitAmount, this.rightHindLeg.z, 3.0F);
            this.leftHindLeg.z = lerp(sitAmount, this.leftHindLeg.z, 3.0F);
        } else {
            this.body.xRot = rotLerpRad(sitAmount, this.body.xRot, 1.7407963F);
            this.head.xRot = rotLerpRad(sitAmount, this.head.xRot, (float) (Math.PI / 2));
        }
        this.rightFrontLeg.zRot = -0.27079642F;
        this.leftFrontLeg.zRot = 0.27079642F;
        this.rightHindLeg.zRot = 0.5707964F;
        this.leftHindLeg.zRot = -0.5707964F;
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    /** Mth.rotLerpRad. */
    private static float rotLerpRad(float t, float a, float b) {
        float diff = b - a;
        while (diff < -(float) Math.PI) {
            diff += (float) (Math.PI * 2);
        }
        while (diff >= (float) Math.PI) {
            diff -= (float) (Math.PI * 2);
        }
        return a + t * diff;
    }
}
