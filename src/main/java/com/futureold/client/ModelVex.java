package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.entity.EntityVex;

/** Vex model: bobbing arms, flapping wings, arms forward while charging. */
public class ModelVex extends ModelBase {

    private static final float PI = (float) Math.PI;

    final ModelRenderer root;
    final ModelRenderer head;
    final ModelRenderer body;
    final ModelRenderer rightArm;
    final ModelRenderer leftArm;
    private final ModelRenderer rightWing;
    private final ModelRenderer leftWing;

    public ModelVex() {
        this.textureWidth = 32;
        this.textureHeight = 32;
        this.root = new ModelRenderer(this, 0, 0);
        this.root.setRotationPoint(0.0F, -2.5F, 0.0F);
        this.head = new ModelRenderer(this, 0, 0);
        this.head.addBox(-2.5F, -5.0F, -2.5F, 5, 5, 5);
        this.head.setRotationPoint(0.0F, 20.0F, 0.0F);
        this.root.addChild(this.head);
        this.body = new ModelRenderer(this, 0, 10);
        this.body.addBox(-1.5F, 0.0F, -1.0F, 3, 4, 2);
        this.body.setTextureOffset(0, 16)
            .addBox(-1.5F, 1.0F, -1.0F, 3, 5, 2, -0.2F);
        this.body.setRotationPoint(0.0F, 20.0F, 0.0F);
        this.root.addChild(this.body);
        this.rightArm = new ModelRenderer(this, 23, 0);
        this.rightArm.addBox(-1.25F, -0.5F, -1.0F, 2, 4, 2, -0.1F);
        this.rightArm.setRotationPoint(-1.75F, 0.25F, 0.0F);
        this.body.addChild(this.rightArm);
        this.leftArm = new ModelRenderer(this, 23, 6);
        this.leftArm.addBox(-0.75F, -0.5F, -1.0F, 2, 4, 2, -0.1F);
        this.leftArm.setRotationPoint(1.75F, 0.25F, 0.0F);
        this.body.addChild(this.leftArm);
        this.leftWing = new ModelRenderer(this, 16, 14);
        this.leftWing.mirror = true;
        this.leftWing.addBox(0.0F, 0.0F, 0.0F, 0, 5, 8);
        this.leftWing.setRotationPoint(0.5F, 1.0F, 1.0F);
        this.body.addChild(this.leftWing);
        this.rightWing = new ModelRenderer(this, 16, 14);
        this.rightWing.addBox(0.0F, 0.0F, 0.0F, 0, 5, 8);
        this.rightWing.setRotationPoint(-0.5F, 1.0F, 1.0F);
        this.body.addChild(this.rightWing);
    }

    @Override
    public void render(Entity e, float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale) {
        setRotationAngles(limbSwing, limbAmount, age, headYaw, headPitch, scale, e);
        this.root.render(scale);
    }

    /** setupAnim (from the pose of the layer). */
    @Override
    public void setRotationAngles(float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale, Entity e) {
        boolean charging = e instanceof EntityVex && ((EntityVex) e).isCharging();
        boolean rightItem = e instanceof EntityVex && ((EntityVex) e).getHeldItem() != null;
        this.head.rotateAngleY = headYaw * PI / 180.0F;
        this.head.rotateAngleX = headPitch * PI / 180.0F;
        this.rightArm.rotateAngleX = this.rightArm.rotateAngleY = 0.0F;
        this.leftArm.rotateAngleX = this.leftArm.rotateAngleY = 0.0F;
        float movingArmZBob = MathHelper.cos(age * 5.5F * PI / 180.0F) * 0.1F;
        this.rightArm.rotateAngleZ = PI / 5.0F + movingArmZBob;
        this.leftArm.rotateAngleZ = -(PI / 5.0F + movingArmZBob);
        if (charging) {
            this.body.rotateAngleX = 0.0F;
            setArmsCharging(rightItem, false, movingArmZBob);
        } else {
            this.body.rotateAngleX = PI / 20.0F;
        }
        this.leftWing.rotateAngleY = 1.0995574F
            + MathHelper.cos(age * EntityVex.FLAP_DEGREES_PER_TICK * PI / 180.0F) * PI / 180.0F * 16.2F;
        this.rightWing.rotateAngleY = -this.leftWing.rotateAngleY;
        this.leftWing.rotateAngleX = 0.47123888F;
        this.leftWing.rotateAngleZ = -0.47123888F;
        this.rightWing.rotateAngleX = 0.47123888F;
        this.rightWing.rotateAngleZ = 0.47123888F;
    }

    private void setArmsCharging(boolean hasItemInRightHand, boolean hasItemInLeftHand, float movingArmZBob) {
        if (!hasItemInRightHand && !hasItemInLeftHand) {
            this.rightArm.rotateAngleX = -1.2217305F;
            this.rightArm.rotateAngleY = PI / 12.0F;
            this.rightArm.rotateAngleZ = -0.47123888F - movingArmZBob;
            this.leftArm.rotateAngleX = -1.2217305F;
            this.leftArm.rotateAngleY = -PI / 12.0F;
            this.leftArm.rotateAngleZ = 0.47123888F + movingArmZBob;
            return;
        }
        if (hasItemInRightHand) {
            this.rightArm.rotateAngleX = PI * 7.0F / 6.0F;
            this.rightArm.rotateAngleY = PI / 12.0F;
            this.rightArm.rotateAngleZ = -0.47123888F - movingArmZBob;
        }
        if (hasItemInLeftHand) {
            this.leftArm.rotateAngleX = PI * 7.0F / 6.0F;
            this.leftArm.rotateAngleY = -PI / 12.0F;
            this.leftArm.rotateAngleZ = 0.47123888F + movingArmZBob;
        }
    }
}
