package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** 26.3's villager models, adult and baby, each also without a head for layers under a hat. */
public class ModelVillager26 extends ModelBase {

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart arms;
    /** The head shake of this draw (VillagerRenderState.isUnhappy). */
    public boolean unhappy;

    public ModelVillager26(boolean baby, boolean noHat) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (baby) {
            // BabyVillagerModel.createBodyModel
            this.arms = this.root.child("arms", part().pose(0.0F, 17.5F, 0.0F));
            this.arms.child(
                "right_hand",
                part().box(36, 15, -1.0F, -2.4925F, -1.8401F, 2, 4, 2)
                    .box(16, 15, 5.0F, -2.4925F, -1.8401F, 2, 4, 2)
                    .pose(-3.0F, 1.4025F, -0.9599F, -1.0472F, 0.0F, 0.0F));
            this.arms.child(
                "middlearm_r1",
                part().box(24, 17, -2.0F, -0.9924F, -0.9825F, 4, 2, 2)
                    .pose(0.0F, 0.9024F, -1.8175F, -1.0472F, 0.0F, 0.0F));
            this.rightLeg = this.root.child("right_leg", part().box(8, 23, -1.0F, -0.5F, -1.0F, 2, 3, 2)
                .pose(-1.0F, 21.5F, 0.0F));
            this.leftLeg = this.root.child("left_leg", part().box(0, 23, -1.0F, -0.5F, -1.0F, 2, 3, 2)
                .pose(1.0F, 21.5F, 0.0F));
            this.head = this.root.child("head", part().pose(0.0F, 16.0F, 0.0F));
            if (!noHat) {
                this.head.box(0, 0, -4.0F, -8.0F, -3.5F, 8, 8, 7);
                this.head.child("hat", part().box(0, 30, -4.0F, -4.0F, -3.5F, 8, 8, 7, 0.3F)
                    .pose(0.0F, -4.0F, 0.0F));
                this.head.child("hat_rim", part().box(0, 45, -7.0F, -0.5F, -6.0F, 14, 1, 12)
                    .pose(0.0F, -4.5F, 0.0F));
                this.head.child("nose", part().box(23, 0, -1.0F, 0.0F, -0.5F, 2, 2, 1)
                    .pose(0.0F, -2.0F, -4.0F));
            }
            this.root.child("body", part().box(0, 15, -2.0F, -2.75F, -1.5F, 4, 5, 3)
                .pose(0.0F, 18.75F, 0.0F));
            this.root.child("bb_main", part().box(16, 21, -2.5F, -8.0F, -1.5F, 4, 6, 3, 0.2F)
                .pose(0.5F, 24.0F, 0.0F));
        } else {
            // VillagerModel.createBodyModel
            this.head = this.root.child("head", part());
            if (!noHat) {
                this.head.box(0, 0, -4.0F, -10.0F, -4.0F, 8, 10, 8);
                ModelPart hat = this.head.child("hat", part().box(32, 0, -4.0F, -10.0F, -4.0F, 8, 10, 8, 0.51F));
                hat.child("hat_rim", part().box(30, 47, -8.0F, -8.0F, -6.0F, 16, 16, 1)
                    .pose(0.0F, 0.0F, 0.0F, (float) (-Math.PI / 2.0D), 0.0F, 0.0F));
                this.head.child("nose", part().box(24, 0, -1.0F, -1.0F, -6.0F, 2, 4, 2)
                    .pose(0.0F, -2.0F, 0.0F));
            }
            ModelPart body = this.root.child("body", part().box(16, 20, -4.0F, 0.0F, -3.0F, 8, 12, 6));
            body.child("jacket", part().box(0, 38, -4.0F, 0.0F, -3.0F, 8, 20, 6, 0.5F));
            this.arms = this.root.child(
                "arms",
                part().box(44, 22, -8.0F, -2.0F, -2.0F, 4, 8, 4)
                    .boxMirrored(44, 22, 4.0F, -2.0F, -2.0F, 4, 8, 4)
                    .box(40, 38, -4.0F, 2.0F, -2.0F, 8, 4, 4)
                    .pose(0.0F, 3.0F, -1.0F, -0.75F, 0.0F, 0.0F));
            this.rightLeg = this.root.child("right_leg", part().box(0, 22, -2.0F, 0.0F, -2.0F, 4, 12, 4)
                .pose(-2.0F, 12.0F, 0.0F));
            this.leftLeg = this.root.child("left_leg", part().boxMirrored(0, 22, -2.0F, 0.0F, -2.0F, 4, 12, 4)
                .pose(2.0F, 12.0F, 0.0F));
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        setRotationAngles(limbSwing, limbAmount, ageInTicks, headYaw, headPitch, scale, entity);
        this.root.render(scale);
    }

    /** VillagerModel.setupAnim. */
    @Override
    public void setRotationAngles(float limbSwing, float limbAmount, float ageInTicks, float headYaw, float headPitch,
        float scale, Entity entity) {
        this.root.resetPoseAll();
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        if (this.unhappy) {
            this.head.zRot = 0.3F * MathHelper.sin(0.45F * ageInTicks);
            this.head.xRot = 0.4F;
        } else {
            this.head.zRot = 0.0F;
        }
        this.rightLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbAmount * 0.5F;
        this.leftLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbAmount * 0.5F;
        this.rightLeg.yRot = 0.0F;
        this.leftLeg.yRot = 0.0F;
    }

    /** translateToArms: the root's and the arms' poses (CrossedArmsItemLayer). */
    public void translateToArms(float scale) {
        this.root.translateAndRotate(scale);
        this.arms.translateAndRotate(scale);
    }
}
