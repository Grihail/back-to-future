package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;

import com.futureold.client.anim.CreakingAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityCreaking;

/** Creaking model with 26.3 keyframe animations. */
final class ModelCreaking extends ModelBase {

    private final ModelPart mesh;
    private final ModelPart head;
    private final KeyframeAnimation walkAnimation, attackAnimation, invulnerableAnimation, deathAnimation;

    ModelCreaking(boolean eyesOnly) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.mesh = new ModelPart(this);
        boolean all = !eyesOnly;
        ModelPart root = this.mesh.child("root", new ModelPart(this).pose(0.0F, 24.0F, 0.0F));
        ModelPart upperBody = root.child("upper_body", new ModelPart(this).pose(-1.0F, -19.0F, 0.0F));
        this.head = upperBody.child("head", new ModelPart(this).pose(-3.0F, -11.0F, 0.0F));
        this.head.box(0, 0, -3.0F, -10.0F, -3.0F, 6, 10, 6)
            .box(28, 31, -3.0F, -13.0F, -3.0F, 6, 3, 6)
            .box(12, 40, 3.0F, -13.0F, 0.0F, 9, 14, 0)
            .box(34, 12, -12.0F, -14.0F, 0.0F, 9, 14, 0);
        ModelPart body = upperBody.child("body", new ModelPart(this).pose(0.0F, -7.0F, 1.0F));
        ModelPart rightArm = upperBody.child("right_arm", new ModelPart(this).pose(-7.0F, -9.5F, 1.5F));
        ModelPart leftArm = upperBody.child("left_arm", new ModelPart(this).pose(6.0F, -9.0F, 0.5F));
        ModelPart leftLeg = root.child("left_leg", new ModelPart(this).pose(1.5F, -16.0F, 0.5F));
        ModelPart rightLeg = root.child("right_leg", new ModelPart(this).pose(-1.0F, -17.5F, 0.5F));
        if (all) {
            body.box(0, 16, 0.0F, -3.0F, -3.0F, 6, 13, 5)
                .box(24, 0, -6.0F, -4.0F, -3.0F, 6, 7, 5);
            rightArm.box(22, 13, -2.0F, -1.5F, -1.5F, 3, 21, 3)
                .box(46, 0, -2.0F, 19.5F, -1.5F, 3, 4, 3);
            leftArm.box(30, 40, 0.0F, -1.0F, -1.5F, 3, 16, 3)
                .box(52, 12, 0.0F, -5.0F, -1.5F, 3, 4, 3)
                .box(52, 19, 0.0F, 15.0F, -1.5F, 3, 4, 3);
            leftLeg.box(42, 40, -1.5F, 0.0F, -1.5F, 3, 16, 3)
                .box(45, 55, -1.5F, 15.7F, -4.5F, 5, 0, 9);
            rightLeg.box(0, 34, -3.0F, -1.5F, -1.5F, 3, 19, 3)
                .box(45, 46, -5.0F, 17.2F, -4.5F, 5, 0, 9)
                .box(12, 34, -3.0F, -4.5F, -1.5F, 3, 3, 3);
        }
        this.walkAnimation = CreakingAnimation.CREAKING_WALK.bake(root);
        this.attackAnimation = CreakingAnimation.CREAKING_ATTACK.bake(root);
        this.invulnerableAnimation = CreakingAnimation.CREAKING_INVULNERABLE.bake(root);
        this.deathAnimation = CreakingAnimation.CREAKING_DEATH.bake(root);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        EntityCreaking creaking = (EntityCreaking) entity;
        this.mesh.resetPoseAll();
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        if (creaking.canMove()) {
            this.walkAnimation.applyWalk(limbSwing, limbSwingAmount, 1.0F, 1.0F);
        }
        this.attackAnimation.apply(creaking.attackAnimationState, ageInTicks);
        this.invulnerableAnimation.apply(creaking.invulnerabilityAnimationState, ageInTicks);
        this.deathAnimation.apply(creaking.deathAnimationState, ageInTicks);
        this.mesh.render(scale);
    }
}
