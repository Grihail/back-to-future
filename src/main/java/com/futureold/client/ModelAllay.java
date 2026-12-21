package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.entity.EntityAllay;

/** Allay model: flapping wings, bobbing, leaning in flight, raised arms when holding an item, dancing. */
public class ModelAllay extends ModelBase {

    private static final float PI = (float) Math.PI;
    private static final float DEG = PI / 180.0F;
    private static final float MAX_HAND_HOLDING_ITEM_X_ROT_RAD = -1.134464F;
    private static final float MIN_HAND_HOLDING_ITEM_X_ROT_RAD = -PI / 3.0F;

    final ModelRenderer root;
    final ModelRenderer head;
    final ModelRenderer body;
    final ModelRenderer rightArm;
    final ModelRenderer leftArm;
    private final ModelRenderer rightWing;
    private final ModelRenderer leftWing;
    private float partial;

    public ModelAllay() {
        this.textureWidth = 32;
        this.textureHeight = 32;
        this.root = new ModelRenderer(this, 0, 0);
        this.head = new ModelRenderer(this, 0, 0);
        this.head.addBox(-2.5F, -5.0F, -2.5F, 5, 5, 5);
        this.root.addChild(this.head);
        this.body = new ModelRenderer(this, 0, 10);
        this.body.addBox(-1.5F, 0.0F, -1.0F, 3, 4, 2);
        this.body.setTextureOffset(0, 16)
            .addBox(-1.5F, 0.0F, -1.0F, 3, 5, 2, -0.2F);
        this.root.addChild(this.body);
        this.rightArm = new ModelRenderer(this, 23, 0);
        this.rightArm.addBox(-0.75F, -0.5F, -1.0F, 1, 4, 2, -0.01F);
        this.body.addChild(this.rightArm);
        this.leftArm = new ModelRenderer(this, 23, 6);
        this.leftArm.addBox(-0.25F, -0.5F, -1.0F, 1, 4, 2, -0.01F);
        this.body.addChild(this.leftArm);
        this.rightWing = new ModelRenderer(this, 16, 14);
        this.rightWing.addBox(0.0F, 1.0F, 0.0F, 0, 5, 8);
        this.body.addChild(this.rightWing);
        this.leftWing = new ModelRenderer(this, 16, 14);
        this.leftWing.addBox(0.0F, 1.0F, 0.0F, 0, 5, 8);
        this.body.addChild(this.leftWing);
        resetPose();
    }

    /** The parts' poses of createBodyLayer (ModelPart.resetPose). */
    private void resetPose() {
        pose(this.root, 0.0F, 23.5F, 0.0F);
        pose(this.head, 0.0F, -3.99F, 0.0F);
        pose(this.body, 0.0F, -4.0F, 0.0F);
        pose(this.rightArm, -1.75F, 0.5F, 0.0F);
        pose(this.leftArm, 1.75F, 0.5F, 0.0F);
        pose(this.rightWing, -0.5F, 0.0F, 0.6F);
        pose(this.leftWing, 0.5F, 0.0F, 0.6F);
    }

    private static void pose(ModelRenderer part, float x, float y, float z) {
        part.setRotationPoint(x, y, z);
        part.rotateAngleX = part.rotateAngleY = part.rotateAngleZ = 0.0F;
    }

    @Override
    public void setLivingAnimations(net.minecraft.entity.EntityLivingBase e, float limbSwing, float limbAmount,
        float partial) {
        this.partial = partial;
    }

    @Override
    public void render(Entity e, float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale) {
        setRotationAngles(limbSwing, limbAmount, age, headYaw, headPitch, scale, e);
        this.root.render(scale);
    }

    /** setupAnim. */
    @Override
    public void setRotationAngles(float animationPos, float animationSpeed, float ageInTicks, float headYaw,
        float headPitch, float scale, Entity e) {
        resetPose();
        boolean dancing = false;
        boolean spinning = false;
        float spinningRotation = 0.0F;
        float holdingItemFactor = 0.0F;
        if (e instanceof EntityAllay) {
            EntityAllay allay = (EntityAllay) e;
            dancing = allay.isDancing();
            spinning = allay.isSpinning();
            spinningRotation = allay.getSpinningProgress(this.partial);
            holdingItemFactor = allay.getHoldingItemAnimationProgress(this.partial);
        }
        float flapSpeed = ageInTicks * 20.0F * DEG + animationPos;
        float flapAmount = MathHelper.cos(flapSpeed) * PI * 0.15F + animationSpeed;
        float idleBobSpeed = ageInTicks * 9.0F * DEG;
        float flyingFactor = Math.min(animationSpeed / 0.3F, 1.0F);
        float idleBobFactor = 1.0F - flyingFactor;
        if (dancing) {
            float danceSpeed = ageInTicks * 8.0F * DEG + animationSpeed;
            float danceFrequency = MathHelper.cos(danceSpeed) * 16.0F * DEG;
            float headTiltZ = MathHelper.cos(danceSpeed) * 14.0F * DEG;
            float headTiltY = MathHelper.cos(danceSpeed) * 30.0F * DEG;
            this.root.rotateAngleY = spinning ? PI * 4.0F * spinningRotation : this.root.rotateAngleY;
            this.root.rotateAngleZ = danceFrequency * (1.0F - spinningRotation);
            this.head.rotateAngleY = headTiltY * (1.0F - spinningRotation);
            this.head.rotateAngleZ = headTiltZ * (1.0F - spinningRotation);
        } else {
            this.head.rotateAngleX = headPitch * DEG;
            this.head.rotateAngleY = headYaw * DEG;
        }
        this.rightWing.rotateAngleX = 0.43633232F * (1.0F - flyingFactor);
        this.rightWing.rotateAngleY = -PI / 4.0F + flapAmount;
        this.leftWing.rotateAngleX = 0.43633232F * (1.0F - flyingFactor);
        this.leftWing.rotateAngleY = PI / 4.0F - flapAmount;
        this.body.rotateAngleX = flyingFactor * PI / 4.0F;
        float armFlyingRotX = holdingItemFactor * (MIN_HAND_HOLDING_ITEM_X_ROT_RAD
            + flyingFactor * (MAX_HAND_HOLDING_ITEM_X_ROT_RAD - MIN_HAND_HOLDING_ITEM_X_ROT_RAD));
        this.root.rotationPointY += (float) Math.cos(idleBobSpeed) * 0.25F * idleBobFactor;
        this.rightArm.rotateAngleX = armFlyingRotX;
        this.leftArm.rotateAngleX = armFlyingRotX;
        float armIdleBobFactor = idleBobFactor * (1.0F - holdingItemFactor);
        float armIdleBobAmount = 0.43633232F
            - MathHelper.cos(idleBobSpeed + PI * 3.0F / 2.0F) * PI * 0.075F * armIdleBobFactor;
        this.leftArm.rotateAngleZ = -armIdleBobAmount;
        this.rightArm.rotateAngleZ = armIdleBobAmount;
        this.rightArm.rotateAngleY = 0.27925268F * holdingItemFactor;
        this.leftArm.rotateAngleY = -0.27925268F * holdingItemFactor;
    }
}
