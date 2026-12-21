package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityGoat;

/** Goat model, adult and baby, with horns and the head lowered to ram. */
public class ModelGoat extends ModelBase {

    private final boolean baby;
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart leftHorn;
    private final ModelPart rightHorn;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;

    public ModelGoat(boolean baby) {
        this.baby = baby;
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (baby) {
            // BabyGoatModel.createBodyLayer
            this.leftHindLeg = this.root.child(
                "left_hind_leg",
                part().box(29, 12, -1.0F, -0.5F, -1.0F, 2, 5, 2)
                    .pose(1.5F, 19.5F, 3.0F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().box(21, 12, -1.0F, -0.5F, -1.0F, 2, 5, 2)
                    .pose(-1.5F, 19.5F, 3.0F));
            this.rightFrontLeg = this.root.child(
                "right_front_leg",
                part().box(21, 5, -1.0F, -0.5F, -1.0F, 2, 5, 2)
                    .pose(-1.5F, 19.5F, -2.0F));
            this.leftFrontLeg = this.root.child(
                "left_front_leg",
                part().box(29, 5, -1.0F, -0.5F, -1.0F, 2, 5, 2)
                    .pose(1.5F, 19.5F, -2.0F));
            this.root.child(
                "body",
                part().box(0, 10, -3.0F, -2.3F, -4.5F, 6, 5, 9)
                    .box(0, 24, -2.5F, -2.2F, -4.0F, 5, 4, 8)
                    .pose(0.0F, 17.8F, 0.0F));
            this.head = this.root.child(
                "head",
                part().box(0, 0, -2.0F, -3.8126F, -5.1548F, 4, 4, 6)
                    .pose(0.0F, 15.5F, -3.0F, 0.4363F, 0.0F, 0.0F));
            this.rightHorn = this.head.child(
                "right_horn",
                part().boxMirrored(24, 0, 0.0F, -4.5F, 0.0F, 1, 2, 1)
                    .pose(-1.5F, -1.5F, -1.0F, (float) (-Math.PI / 8.0D), 0.0F, 0.0F));
            this.leftHorn = this.head.child(
                "left_horn",
                part().boxMirrored(24, 0, 2.0F, -4.5F, 0.0F, 1, 2, 1)
                    .pose(-1.5F, -1.5F, -1.0F, (float) (-Math.PI / 8.0D), 0.0F, 0.0F));
            this.head.child(
                "right_ear",
                part().boxMirrored(0, 12, -2.0F, -0.5F, -0.5F, 2, 1, 1)
                    .pose(-1.7F, -2.3126F, 0.1452F, 0.0F, -0.5236F, 0.0F));
            this.head.child(
                "left_ear",
                part().box(0, 12, 0.0F, -0.5F, -0.5F, 2, 1, 1)
                    .pose(1.7F, -2.3126F, 0.1452F, 0.0F, 0.5236F, 0.0F));
            this.head.child(
                "HeadMain",
                part().box(0, 0, -2.0F, -2.5F, -4.0F, 4, 4, 6)
                    .pose(0.0F, -1.3126F, -1.1548F));
        } else {
            // GoatModel.createBodyLayer
            this.head = this.root.child(
                "head",
                part().box(2, 61, -6.0F, -11.0F, -10.0F, 3, 2, 1)
                    .boxMirrored(2, 61, 2.0F, -11.0F, -10.0F, 3, 2, 1)
                    // the builder is still mirrored from the left ear
                    .boxMirrored(23, 52, -0.5F, -3.0F, -14.0F, 0, 7, 5)
                    .pose(1.0F, 14.0F, 0.0F));
            this.leftHorn = this.head.child(
                "left_horn",
                part().box(12, 55, -0.01F, -16.0F, -10.0F, 2, 7, 2)
                    .pose(0.0F, 0.0F, 0.0F));
            this.rightHorn = this.head.child(
                "right_horn",
                part().box(12, 55, -2.99F, -16.0F, -10.0F, 2, 7, 2)
                    .pose(0.0F, 0.0F, 0.0F));
            this.head.child(
                "nose",
                part().box(34, 46, -3.0F, -4.0F, -8.0F, 5, 7, 10)
                    .pose(0.0F, -8.0F, -8.0F, 0.9599F, 0.0F, 0.0F));
            this.root.child(
                "body",
                part().box(1, 1, -4.0F, -17.0F, -7.0F, 9, 11, 16)
                    .box(0, 28, -5.0F, -18.0F, -8.0F, 11, 14, 11)
                    .pose(0.0F, 24.0F, 0.0F));
            this.leftHindLeg = this.root.child(
                "left_hind_leg",
                part().box(36, 29, 0.0F, 4.0F, 0.0F, 3, 6, 3)
                    .pose(1.0F, 14.0F, 4.0F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().box(49, 29, 0.0F, 4.0F, 0.0F, 3, 6, 3)
                    .pose(-3.0F, 14.0F, 4.0F));
            this.leftFrontLeg = this.root.child(
                "left_front_leg",
                part().box(49, 2, 0.0F, 0.0F, 0.0F, 3, 10, 3)
                    .pose(1.0F, 14.0F, -6.0F));
            this.rightFrontLeg = this.root.child(
                "right_front_leg",
                part().box(35, 2, 0.0F, 0.0F, 0.0F, 3, 10, 3)
                    .pose(-3.0F, 14.0F, -6.0F));
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        // QuadrupedModel.setupAnim (a baby's limb swing comes tripled from RendererLivingEntity)
        float pos = limbSwing;
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        this.rightHindLeg.xRot = MathHelper.cos(pos * 0.6662F) * 1.4F * limbSwingAmount;
        this.leftHindLeg.xRot = MathHelper.cos(pos * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.rightFrontLeg.xRot = MathHelper.cos(pos * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.leftFrontLeg.xRot = MathHelper.cos(pos * 0.6662F) * 1.4F * limbSwingAmount;
        // GoatModel.setupAnim
        float rammingXHeadRot = 0.0F;
        if (entity instanceof EntityGoat) {
            EntityGoat goat = (EntityGoat) entity;
            this.leftHorn.visible = goat.hasLeftHorn();
            this.rightHorn.visible = goat.hasRightHorn();
            rammingXHeadRot = goat.getRammingXHeadRot();
        }
        if (rammingXHeadRot != 0.0F) {
            this.head.xRot = rammingXHeadRot;
        } else if (this.baby) {
            // BabyGoatModel.setupAnim
            this.head.xRot = (float) (Math.PI / 8.0D);
        }
        this.root.render(scale);
    }
}
