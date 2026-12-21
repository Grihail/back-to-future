package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityLlama;

/** 26.3's llama models, adult and baby, with chests and a slightly larger copy for the decor layer. */
public class ModelLlama extends ModelBase {

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    private final ModelPart rightChest;
    private final ModelPart leftChest;

    public ModelLlama(boolean baby, float g) {
        this.textureWidth = baby ? 64 : 128;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        float halfPi = (float) (Math.PI / 2.0D);
        if (baby) {
            // BabyLlamaModel.createBodyLayer
            this.head = this.root.child(
                "head",
                part().box(0, 0, -3.0F, -9.0F, -4.0F, 6, 11, 4, g)
                    .box(0, 15, -1.5F, -7.0F, -7.0F, 3, 3, 3, g)
                    .box(20, 4, 0.5F, -11.0F, -3.0F, 2, 2, 2, g)
                    .box(20, 0, -2.5F, -11.0F, -3.0F, 2, 2, 2, g)
                    .pose(0.0F, 12.0F, -4.0F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().box(0, 45, -1.4F, -0.5F, -1.5F, 3, 8, 3, g)
                    .pose(-2.5F, 16.5F, 4.5F));
            this.leftHindLeg = this.root.child(
                "left_hind_leg",
                part().box(12, 45, -1.6F, -0.5F, -1.5F, 3, 8, 3, g)
                    .pose(2.5F, 16.5F, 4.5F));
            this.rightFrontLeg = this.root.child(
                "right_front_leg",
                part().box(0, 34, -1.4F, -0.5F, -1.5F, 3, 8, 3, g)
                    .pose(-2.5F, 16.5F, -3.5F));
            this.leftFrontLeg = this.root.child(
                "left_front_leg",
                part().box(12, 34, -1.6F, -0.5F, -1.5F, 3, 8, 3, g)
                    .pose(2.5F, 16.5F, -3.5F));
            this.root.child(
                "body",
                part().box(0, 15, -4.0F, -3.0F, -8.5F, 8, 6, 13, g)
                    .pose(0.0F, 14.0F, 2.5F));
            this.rightChest = this.root.child(
                "right_chest",
                part().box(45, 28, -3.0F, 0.0F, 0.0F, 8, 8, 3, g)
                    .pose(-8.5F, 4.0F, 3.0F, 0.0F, halfPi, 0.0F));
            this.leftChest = this.root.child(
                "left_chest",
                part().box(45, 41, -3.0F, 0.0F, 0.0F, 8, 8, 3, g)
                    .pose(5.5F, 4.0F, 3.0F, 0.0F, halfPi, 0.0F));
        } else {
            // LlamaModel.createBodyLayer
            this.head = this.root.child(
                "head",
                part().box(0, 0, -2.0F, -14.0F, -10.0F, 4, 4, 9, g)
                    .box(0, 14, -4.0F, -16.0F, -6.0F, 8, 18, 6, g)
                    .box(17, 0, -4.0F, -19.0F, -4.0F, 3, 3, 2, g)
                    .box(17, 0, 1.0F, -19.0F, -4.0F, 3, 3, 2, g)
                    .pose(0.0F, 7.0F, -6.0F));
            this.root.child(
                "body",
                part().box(29, 0, -6.0F, -10.0F, -7.0F, 12, 18, 10, g)
                    .pose(0.0F, 5.0F, 2.0F, halfPi, 0.0F, 0.0F));
            this.rightChest = this.root.child(
                "right_chest",
                part().box(45, 28, -3.0F, 0.0F, 0.0F, 8, 8, 3, g)
                    .pose(-8.5F, 3.0F, 3.0F, 0.0F, halfPi, 0.0F));
            this.leftChest = this.root.child(
                "left_chest",
                part().box(45, 41, -3.0F, 0.0F, 0.0F, 8, 8, 3, g)
                    .pose(5.5F, 3.0F, 3.0F, 0.0F, halfPi, 0.0F));
            this.rightHindLeg = this.root.child("right_hind_leg", leg(g).pose(-3.5F, 10.0F, 6.0F));
            this.leftHindLeg = this.root.child("left_hind_leg", leg(g).pose(3.5F, 10.0F, 6.0F));
            this.rightFrontLeg = this.root.child("right_front_leg", leg(g).pose(-3.5F, 10.0F, -5.0F));
            this.leftFrontLeg = this.root.child("left_front_leg", leg(g).pose(3.5F, 10.0F, -5.0F));
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    private ModelPart leg(float g) {
        return part().box(29, 29, -2.0F, 0.0F, -2.0F, 4, 14, 4, g);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        // setupAnim
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        this.rightHindLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        this.leftHindLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.rightFrontLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.leftFrontLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        // LlamaRenderer: the chests of an adult with one
        boolean chest = entity instanceof EntityLlama && !((EntityLlama) entity).isChild()
            && ((EntityLlama) entity).hasChest();
        this.rightChest.visible = chest;
        this.leftChest.visible = chest;
        this.root.render(scale);
    }
}
