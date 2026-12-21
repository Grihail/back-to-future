package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** Wolf models, adult and pup, with tail wag, sitting and shaking off water. */
public class ModelWolf26 extends ModelBase {

    /** The frame's partial tick (the renderer sets it). */
    public float partial;

    private final boolean baby;
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    private final ModelPart tail;
    /** The adult's: real_head, upper_body, real_tail. */
    private final ModelPart realHead;
    private final ModelPart upperBody;
    private final ModelPart realTail;

    /** @param inflate the adult's CubeDeformation (0, or the armor's 0.2) */
    public ModelWolf26(boolean baby, float inflate) {
        this.baby = baby;
        this.textureWidth = baby ? 32 : 64;
        this.textureHeight = 32;
        this.root = new ModelPart(this);
        if (baby) {
            createBabyLayer();
        } else {
            createAdultLayer(inflate);
        }
        this.head = this.root.getChild("head");
        this.body = this.root.getChild("body");
        this.rightHindLeg = this.root.getChild("right_hind_leg");
        this.leftHindLeg = this.root.getChild("left_hind_leg");
        this.rightFrontLeg = this.root.getChild("right_front_leg");
        this.leftFrontLeg = this.root.getChild("left_front_leg");
        this.tail = this.root.getChild("tail");
        this.realHead = baby ? null : this.head.getChild("real_head");
        this.upperBody = baby ? null : this.root.getChild("upper_body");
        this.realTail = baby ? null : this.tail.getChild("real_tail");
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** AdultWolfModel.createBodyLayer. */
    private void createAdultLayer(float g) {
        ModelPart head = this.root.child("head", part().pose(-1.0F, 13.5F, -7.0F));
        head.child(
            "real_head",
            part().box(0, 0, -2.0F, -3.0F, -2.0F, 6, 6, 4, g)
                .box(16, 14, -2.0F, -5.0F, 0.0F, 2, 2, 1, g)
                .box(16, 14, 2.0F, -5.0F, 0.0F, 2, 2, 1, g)
                .box(0, 10, -0.5F, -0.001F, -5.0F, 3, 3, 4, g));
        this.root.child(
            "body",
            part().box(18, 14, -3.0F, -2.0F, -3.0F, 6, 9, 6, g)
                .pose(0.0F, 14.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        this.root.child(
            "upper_body",
            part().box(21, 0, -3.0F, -3.0F, -3.0F, 8, 6, 7, g)
                .pose(-1.0F, 14.0F, -3.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        this.root.child(
            "right_hind_leg",
            part().boxMirrored(0, 18, 0.0F, 0.0F, -1.0F, 2, 8, 2, g)
                .pose(-2.5F, 16.0F, 7.0F));
        this.root.child(
            "left_hind_leg",
            part().box(0, 18, 0.0F, 0.0F, -1.0F, 2, 8, 2, g)
                .pose(0.5F, 16.0F, 7.0F));
        this.root.child(
            "right_front_leg",
            part().boxMirrored(0, 18, 0.0F, 0.0F, -1.0F, 2, 8, 2, g)
                .pose(-2.5F, 16.0F, -4.0F));
        this.root.child(
            "left_front_leg",
            part().box(0, 18, 0.0F, 0.0F, -1.0F, 2, 8, 2, g)
                .pose(0.5F, 16.0F, -4.0F));
        ModelPart tail = this.root.child("tail", part().pose(-1.0F, 12.0F, 8.0F, (float) (Math.PI / 5), 0.0F, 0.0F));
        tail.child("real_tail", part().box(9, 18, 0.0F, 0.0F, -1.0F, 2, 8, 2, g));
    }

    /** BabyWolfModel.createBodyLayer. */
    private void createBabyLayer() {
        ModelPart head = this.root.child(
            "head",
            part().box(0, 12, -2.99F, -3.25F, -3.0F, 6, 5, 5, 0.025F)
                .box(17, 12, -1.5F, -0.24F, -5.0F, 3, 2, 2)
                .pose(0.0F, 18.25F, -4.0F));
        head.child(
            "right_ear",
            part().box(0, 5, -1.0F, -1.0F, -0.5F, 2, 2, 1)
                .pose(-2.0F, -4.25F, -0.5F));
        head.child(
            "left_ear",
            part().box(20, 5, -1.0F, -1.0F, -0.5F, 2, 2, 1)
                .pose(2.0F, -4.25F, -0.5F));
        this.root.child(
            "body",
            part().box(0, 0, -3.0F, -2.0F, -4.0F, 6, 4, 8)
                .pose(0.0F, 19.0F, 0.0F));
        this.root.child(
            "right_hind_leg",
            part().box(0, 22, -1.0F, 0.0F, -1.0F, 2, 3, 2)
                .pose(-1.5F, 21.0F, 3.0F));
        this.root.child(
            "left_hind_leg",
            part().box(8, 22, -1.0F, 0.0F, -1.0F, 2, 3, 2)
                .pose(1.5F, 21.0F, 3.0F));
        this.root.child(
            "right_front_leg",
            part().box(0, 0, -1.0F, 0.0F, -1.0F, 2, 3, 2)
                .pose(-1.5F, 21.0F, -3.0F));
        this.root.child(
            "left_front_leg",
            part().box(20, 0, -1.0F, 0.0F, -1.0F, 2, 3, 2)
                .pose(1.5F, 21.0F, -3.0F));
        ModelPart tail = this.root.child("tail", part().pose(0.0F, 19.0F, 3.0F, -0.5236F, 0.0F, 0.0F));
        tail.child(
            "tail_r1",
            part().box(22, 16, -1.0F, -5.7F, -1.0F, 2, 6, 2)
                .pose(0.0F, -0.6F, 0.2F, -3.1F, 0.0F, 0.0F));
    }

    /** WolfModel.setupAnim (with the adult's or the baby's shakeOffWater and setSittingPose), then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        if (!(entity instanceof EntityWolf)) {
            return;
        }
        EntityWolf wolf = (EntityWolf) entity;
        this.root.resetPoseAll();
        if (wolf.isAngry()) {
            this.tail.yRot = 0.0F;
        } else {
            this.tail.yRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        }
        if (wolf.isSitting()) {
            setSittingPose(wolf.isChild() ? 0.5F : 1.0F);
        } else {
            this.rightHindLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
            this.leftHindLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
            this.rightFrontLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
            this.leftFrontLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        }
        shakeOffWater(wolf);
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        this.tail.xRot = wolf.getTailRotation();
        this.root.render(scale);
    }

    private void shakeOffWater(EntityWolf wolf) {
        float headRoll = wolf.getInterestedAngle(this.partial);
        this.body.zRot = wolf.getShakeAngle(this.partial, -0.16F);
        if (this.baby) {
            this.head.zRot = headRoll + wolf.getShakeAngle(this.partial, 0.0F);
            this.tail.zRot = wolf.getShakeAngle(this.partial, -0.2F);
        } else {
            this.realHead.zRot = headRoll + wolf.getShakeAngle(this.partial, 0.0F);
            this.upperBody.zRot = wolf.getShakeAngle(this.partial, -0.08F);
            this.realTail.zRot = wolf.getShakeAngle(this.partial, -0.2F);
        }
    }

    private void setSittingPose(float ageScale) {
        this.body.y += 4.0F * ageScale;
        this.body.z -= 2.0F * ageScale;
        this.body.xRot = (float) (Math.PI / 4);
        this.tail.y += 9.0F * ageScale;
        this.tail.z -= 2.0F * ageScale;
        this.rightHindLeg.y += 6.7F * ageScale;
        this.rightHindLeg.z -= 5.0F * ageScale;
        this.rightHindLeg.xRot = (float) (Math.PI * 3.0 / 2.0);
        this.leftHindLeg.y += 6.7F * ageScale;
        this.leftHindLeg.z -= 5.0F * ageScale;
        this.leftHindLeg.xRot = (float) (Math.PI * 3.0 / 2.0);
        this.rightFrontLeg.xRot = 5.811947F;
        this.rightFrontLeg.x += 0.01F * ageScale;
        this.rightFrontLeg.y += 1.0F * ageScale;
        this.leftFrontLeg.xRot = 5.811947F;
        this.leftFrontLeg.x -= 0.01F * ageScale;
        this.leftFrontLeg.y += 1.0F * ageScale;
        if (this.baby) {
            this.body.xRot -= (float) (Math.PI / 2);
        } else {
            this.upperBody.y += 2.0F;
            this.upperBody.xRot = (float) (Math.PI * 2.0 / 5.0);
            this.upperBody.yRot = 0.0F;
        }
    }
}
