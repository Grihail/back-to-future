package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;

import com.futureold.client.anim.FrogAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityFrog;

/** Frog model with jump, croak, tongue and swim animations. */
public class ModelFrog extends ModelBase {

    private static final float MAX_WALK_ANIMATION_SPEED = 1.5F;
    private static final float MAX_SWIM_ANIMATION_SPEED = 1.0F;
    private static final float WALK_ANIMATION_SCALE_FACTOR = 2.5F;

    private final ModelPart mesh;
    private final ModelPart croakingBody;
    private final KeyframeAnimation jumpAnimation;
    private final KeyframeAnimation croakAnimation;
    private final KeyframeAnimation tongueAnimation;
    private final KeyframeAnimation swimAnimation;
    private final KeyframeAnimation walkAnimation;
    private final KeyframeAnimation idleWaterAnimation;

    public ModelFrog() {
        this.textureWidth = 48;
        this.textureHeight = 48;
        this.mesh = new ModelPart(this);
        createBodyLayer();
        this.croakingBody = this.mesh.getChild("root")
            .getChild("body")
            .getChild("croaking_body");
        this.jumpAnimation = FrogAnimation.FROG_JUMP.bake(this.mesh);
        this.croakAnimation = FrogAnimation.FROG_CROAK.bake(this.mesh);
        this.tongueAnimation = FrogAnimation.FROG_TONGUE.bake(this.mesh);
        this.swimAnimation = FrogAnimation.FROG_SWIM.bake(this.mesh);
        this.walkAnimation = FrogAnimation.FROG_WALK.bake(this.mesh);
        this.idleWaterAnimation = FrogAnimation.FROG_IDLE_WATER.bake(this.mesh);
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** FrogModel.createBodyLayer. */
    private void createBodyLayer() {
        ModelPart modelRoot = this.mesh.child("root", part().pose(0.0F, 24.0F, 0.0F));
        ModelPart body = modelRoot.child(
            "body",
            part().box(3, 1, -3.5F, -2.0F, -8.0F, 7, 3, 9)
                .box(23, 22, -3.5F, -1.0F, -8.0F, 7, 0, 9)
                .pose(0.0F, -2.0F, 4.0F));
        ModelPart head = body.child(
            "head",
            part().box(23, 13, -3.5F, -1.0F, -7.0F, 7, 0, 9)
                .box(0, 13, -3.5F, -2.0F, -7.0F, 7, 3, 9)
                .pose(0.0F, -2.0F, -1.0F));
        ModelPart eyes = head.child("eyes", part().pose(-0.5F, 0.0F, 2.0F));
        eyes.child(
            "right_eye",
            part().box(0, 0, -1.5F, -1.0F, -1.5F, 3, 2, 3)
                .pose(-1.5F, -3.0F, -6.5F));
        eyes.child(
            "left_eye",
            part().box(0, 5, -1.5F, -1.0F, -1.5F, 3, 2, 3)
                .pose(2.5F, -3.0F, -6.5F));
        body.child(
            "croaking_body",
            part().box(26, 5, -3.5F, -0.1F, -2.9F, 7, 2, 3, -0.1F)
                .pose(0.0F, -1.0F, -5.0F));
        body.child(
            "tongue",
            part().box(17, 13, -2.0F, 0.0F, -7.1F, 4, 0, 7)
                .pose(0.0F, -1.01F, 1.0F));
        ModelPart leftArm = body.child(
            "left_arm",
            part().box(0, 32, -1.0F, 0.0F, -1.0F, 2, 3, 3)
                .pose(4.0F, -1.0F, -6.5F));
        leftArm.child(
            "left_hand",
            part().box(18, 40, -4.0F, 0.01F, -4.0F, 8, 0, 8)
                .pose(0.0F, 3.0F, -1.0F));
        ModelPart rightArm = body.child(
            "right_arm",
            part().box(0, 38, -1.0F, 0.0F, -1.0F, 2, 3, 3)
                .pose(-4.0F, -1.0F, -6.5F));
        rightArm.child(
            "right_hand",
            part().box(2, 40, -4.0F, 0.01F, -5.0F, 8, 0, 8)
                .pose(0.0F, 3.0F, 0.0F));
        ModelPart leftLeg = modelRoot.child(
            "left_leg",
            part().box(14, 25, -1.0F, 0.0F, -2.0F, 3, 3, 4)
                .pose(3.5F, -3.0F, 4.0F));
        leftLeg.child(
            "left_foot",
            part().box(2, 32, -4.0F, 0.01F, -4.0F, 8, 0, 8)
                .pose(2.0F, 3.0F, 0.0F));
        ModelPart rightLeg = modelRoot.child(
            "right_leg",
            part().box(0, 25, -2.0F, 0.0F, -2.0F, 3, 3, 4)
                .pose(-3.5F, -3.0F, 4.0F));
        rightLeg.child(
            "right_foot",
            part().box(18, 32, -4.0F, 0.01F, -4.0F, 8, 0, 8)
                .pose(-2.0F, 3.0F, 0.0F));
    }

    /** FrogModel.setupAnim (with FrogRenderer's state: swimming when in water), then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        EntityFrog frog = (EntityFrog) entity;
        this.mesh.resetPoseAll();
        this.jumpAnimation.apply(frog.jumpAnimationState, ageInTicks);
        this.croakAnimation.apply(frog.croakAnimationState, ageInTicks);
        this.tongueAnimation.apply(frog.tongueAnimationState, ageInTicks);
        if (frog.isInWater()) {
            this.swimAnimation
                .applyWalk(limbSwing, limbSwingAmount, MAX_SWIM_ANIMATION_SPEED, WALK_ANIMATION_SCALE_FACTOR);
        } else {
            this.walkAnimation
                .applyWalk(limbSwing, limbSwingAmount, MAX_WALK_ANIMATION_SPEED, WALK_ANIMATION_SCALE_FACTOR);
        }
        this.idleWaterAnimation.apply(frog.swimIdleAnimationState, ageInTicks);
        this.croakingBody.visible = frog.croakAnimationState.isStarted();
        this.mesh.render(scale);
    }
}
