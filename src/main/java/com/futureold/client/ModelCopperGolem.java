package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;

import com.futureold.client.anim.CopperGolemAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityCopperGolem;

/** Copper golem model and its statue poses. */
public class ModelCopperGolem extends ModelBase {

    private static final float MAX_WALK_ANIMATION_SPEED = 2.0F;
    private static final float WALK_ANIMATION_SCALE_FACTOR = 2.5F;

    /** The statue's poses (CopperGolemStatueBlock.Pose), and the golem's own layer. */
    public enum Layer {
        STANDING,
        SITTING,
        RUNNING,
        STAR
    }

    public final ModelPart root;
    public final ModelPart body;
    public final ModelPart head;
    public final ModelPart rightArm;
    public final ModelPart leftArm;
    private final boolean statue;
    private KeyframeAnimation walkAnimation;
    private KeyframeAnimation walkWithItemAnimation;
    private KeyframeAnimation idleAnimation;
    private KeyframeAnimation interactionGetItem;
    private KeyframeAnimation interactionGetNoItem;
    private KeyframeAnimation interactionDropItem;
    private KeyframeAnimation interactionDropNoItem;

    /** The golem's model. */
    public ModelCopperGolem() {
        this(Layer.STANDING, false);
    }

    /** A statue's model of the pose. */
    public ModelCopperGolem(Layer pose, boolean statue) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.statue = statue;
        switch (pose) {
            case SITTING:
                this.root = sittingLayer();
                break;
            case RUNNING:
                this.root = runningLayer();
                break;
            case STAR:
                this.root = starLayer();
                break;
            default:
                this.root = bodyLayer();
                break;
        }
        this.body = this.root.getChild("body");
        this.head = this.body.getChild("head");
        this.rightArm = this.body.getChild("right_arm");
        this.leftArm = this.body.getChild("left_arm");
        if (!statue) {
            this.walkAnimation = CopperGolemAnimation.COPPER_GOLEM_WALK.bake(this.root);
            this.walkWithItemAnimation = CopperGolemAnimation.COPPER_GOLEM_WALK_ITEM.bake(this.root);
            this.idleAnimation = CopperGolemAnimation.COPPER_GOLEM_IDLE.bake(this.root);
            this.interactionGetItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_NOITEM_GET.bake(this.root);
            this.interactionGetNoItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_NOITEM_NOGET.bake(this.root);
            this.interactionDropItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_ITEM_DROP.bake(this.root);
            this.interactionDropNoItem = CopperGolemAnimation.COPPER_GOLEM_CHEST_INTERACTION_ITEM_NODROP
                .bake(this.root);
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** createBodyLayer (its mesh translated 24 down). */
    private ModelPart bodyLayer() {
        ModelPart root = part().pose(0.0F, 24.0F, 0.0F);
        ModelPart body = root.child("body", part().box(0, 15, -4.0F, -6.0F, -3.0F, 8, 6, 6).pose(0.0F, -5.0F, 0.0F));
        body.child(
            "head",
            part().box(0, 0, -4.0F, -5.0F, -5.0F, 8, 5, 10, 0.015F)
                .box(56, 0, -1.0F, -2.0F, -6.0F, 2, 3, 2)
                .box(37, 8, -1.0F, -9.0F, -1.0F, 2, 4, 2, -0.015F)
                .box(37, 0, -2.0F, -13.0F, -2.0F, 4, 4, 4, -0.015F)
                .pose(0.0F, -6.0F, 0.0F));
        body.child("right_arm", part().box(36, 16, -3.0F, -1.0F, -2.0F, 3, 10, 4).pose(-4.0F, -6.0F, 0.0F));
        body.child("left_arm", part().box(50, 16, 0.0F, -1.0F, -2.0F, 3, 10, 4).pose(4.0F, -6.0F, 0.0F));
        root.child("right_leg", part().box(0, 27, -4.0F, 0.0F, -2.0F, 4, 5, 4).pose(0.0F, -5.0F, 0.0F));
        root.child("left_leg", part().box(16, 27, 0.0F, 0.0F, -2.0F, 4, 5, 4).pose(0.0F, -5.0F, 0.0F));
        return root;
    }

    /** createRunningPoseBodyLayer. */
    private ModelPart runningLayer() {
        ModelPart root = part();
        ModelPart body = root.child("body", part().pose(-1.064F, -5.0F, 0.0F));
        body.child(
            "body_r1",
            part().box(0, 15, -4.02F, -6.116F, -3.5F, 8, 6, 6)
                .pose(1.1F, 0.1F, 0.7F, 0.1204F, -0.0064F, -0.0779F));
        body.child(
            "head",
            part().box(0, 0, -4.0F, -5.1F, -5.0F, 8, 5, 10)
                .box(56, 0, -1.02F, -2.1F, -6.0F, 2, 3, 2)
                .box(37, 8, -1.02F, -9.1F, -1.0F, 2, 4, 2, -0.015F)
                .box(37, 0, -2.0F, -13.1F, -2.0F, 4, 4, 4, -0.015F)
                .pose(0.7F, -5.6F, -1.8F));
        ModelPart rightArm = body.child("right_arm", part().pose(-4.0F, -6.0F, 0.0F));
        rightArm.child(
            "right_arm_r1",
            part().box(36, 16, -3.052F, -1.11F, -2.036F, 3, 10, 4)
                .pose(0.7F, -0.248F, -1.62F, 1.0036F, 0.0F, 0.0F));
        ModelPart leftArm = body.child("left_arm", part().pose(4.0F, -6.0F, 0.0F));
        leftArm.child(
            "left_arm_r1",
            part().box(50, 16, 0.032F, -1.1F, -2.0F, 3, 10, 4)
                .pose(0.732F, 0.0F, 0.0F, -0.8715F, -0.0535F, -0.0449F));
        ModelPart rightLeg = root.child("right_leg", part().pose(-3.064F, -5.0F, 0.0F));
        rightLeg.child(
            "right_leg_r1",
            part().box(0, 27, -1.856F, -0.1F, -1.09F, 4, 5, 4)
                .pose(1.048F, 0.0F, -0.9F, -0.8727F, 0.0F, 0.0F));
        ModelPart leftLeg = root.child("left_leg", part().pose(0.936F, -5.0F, 0.0F));
        leftLeg.child(
            "left_leg_r1",
            part().box(16, 27, -2.088F, -0.1F, -2.0F, 4, 5, 4)
                .pose(1.0F, 0.0F, 0.0F, 0.7854F, 0.0F, 0.0F));
        return root;
    }

    /** createSittingPoseBodyLayer. */
    private ModelPart sittingLayer() {
        ModelPart root = part();
        ModelPart body = root.child(
            "body",
            part().box(3, 19, -3.0F, -4.0F, -4.525F, 6, 1, 6)
                .box(0, 15, -4.0F, -3.0F, -3.525F, 8, 6, 6)
                .pose(0.0F, -3.0F, 2.325F));
        body.child(
            "body_r1",
            part().box(3, 18, -4.0F, -3.0F, -2.2F, 8, 6, 3)
                .pose(0.0F, -1.0F, -4.325F, 0.0F, 0.0F, -3.1416F));
        body.child(
            "head",
            part().box(37, 8, -1.0F, -7.0F, -3.3F, 2, 4, 2, -0.015F)
                .box(37, 0, -2.0F, -11.0F, -4.3F, 4, 4, 4, -0.015F)
                .box(0, 0, -4.0F, -3.0F, -7.325F, 8, 5, 10)
                .box(56, 0, -1.0F, 0.0F, -8.325F, 2, 3, 2)
                .pose(0.0F, -6.0F, -0.2F));
        ModelPart rightArm = body.child("right_arm", part().pose(-4.0F, -5.6F, -1.8F, 0.4363F, 0.0F, 0.0F));
        rightArm.child(
            "right_arm_r1",
            part().box(36, 16, -3.075F, -0.9733F, -1.9966F, 3, 10, 4)
                .pose(0.0F, 0.0893F, 0.1198F, -1.0472F, 0.0F, 0.0F));
        ModelPart leftArm = body.child("left_arm", part().pose(4.0F, -5.6F, -1.7F, 0.4363F, 0.0F, 0.0F));
        leftArm.child(
            "left_arm_r1",
            part().box(50, 16, 0.075F, -1.0443F, -1.8997F, 3, 10, 4)
                .pose(0.0F, -0.0015F, -0.0808F, -1.0472F, 0.0F, 0.0F));
        ModelPart rightLeg = root.child("right_leg", part().pose(-2.1F, -2.1F, -2.075F));
        rightLeg.child(
            "right_leg_r1",
            part().box(0, 27, -2.0F, 0.975F, 0.0F, 4, 5, 4)
                .pose(0.05F, -1.9F, 1.075F, -1.5708F, 0.0F, 0.0F));
        ModelPart leftLeg = root.child("left_leg", part().pose(2.0F, -2.0F, -2.075F));
        leftLeg.child(
            "left_leg_r1",
            part().box(16, 27, -2.0F, 0.975F, 0.0F, 4, 5, 4)
                .pose(0.05F, -2.0F, 1.075F, -1.5708F, 0.0F, 0.0F));
        return root;
    }

    /** createStarPoseBodyLayer. */
    private ModelPart starLayer() {
        ModelPart root = part();
        ModelPart body = root.child("body", part().box(0, 15, -4.0F, -6.0F, -3.0F, 8, 6, 6).pose(0.0F, -5.0F, 0.0F));
        body.child(
            "head",
            part().box(0, 0, -4.0F, -5.0F, -5.0F, 8, 5, 10)
                .box(56, 0, -1.0F, -2.0F, -6.0F, 2, 3, 2)
                .box(37, 8, -1.0F, -9.0F, -1.0F, 2, 4, 2, -0.015F)
                .box(37, 0, -2.0F, -13.0F, -2.0F, 4, 4, 4, -0.015F)
                .pose(0.0F, -6.0F, 0.0F));
        ModelPart rightArm = body.child("right_arm", part().pose(-4.0F, -6.0F, 0.0F));
        rightArm.child(
            "right_arm_r1",
            part().box(36, 16, -1.5F, -5.0F, -2.0F, 3, 10, 4)
                .pose(1.0F, 1.0F, 0.0F, 0.0F, 0.0F, 1.9199F));
        rightArm.child("rightItem", part().pose(-1.0F, 7.4F, -1.0F));
        ModelPart leftArm = body.child("left_arm", part().pose(4.0F, -6.0F, 0.0F));
        leftArm.child(
            "left_arm_r1",
            part().box(50, 16, -1.5F, -5.0F, -2.0F, 3, 10, 4)
                .pose(-1.0F, 1.0F, 0.0F, 0.0F, 0.0F, -1.9199F));
        ModelPart rightLeg = root.child("right_leg", part().pose(-3.0F, -5.0F, 0.0F));
        rightLeg.child(
            "right_leg_r1",
            part().box(0, 27, -2.0F, -2.5F, -2.0F, 4, 5, 4)
                .pose(0.35F, 2.0F, 0.01F, 0.0F, 0.0F, 0.2618F));
        ModelPart leftLeg = root.child("left_leg", part().pose(1.0F, -5.0F, 0.0F));
        leftLeg.child(
            "left_leg_r1",
            part().box(16, 27, -2.0F, -2.5F, -2.0F, 4, 5, 4)
                .pose(1.65F, 2.0F, 0.0F, 0.0F, 0.0F, -0.2618F));
        return root;
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
        this.root.render(scale);
    }

    /** setupAnim of the golem (CopperGolemModel) or of a statue (CopperGolemStatueModel). */
    public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch) {
        this.root.resetPoseAll();
        if (this.statue) {
            this.root.y = 0.0F;
            this.root.zRot = (float) Math.PI;
            return;
        }
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        if (!(entity instanceof EntityCopperGolem)) {
            return;
        }
        EntityCopperGolem golem = (EntityCopperGolem) entity;
        if (golem.getHeldItem() == null) {
            this.walkAnimation
                .applyWalk(limbSwing, limbSwingAmount, MAX_WALK_ANIMATION_SPEED, WALK_ANIMATION_SCALE_FACTOR);
        } else {
            this.walkWithItemAnimation
                .applyWalk(limbSwing, limbSwingAmount, MAX_WALK_ANIMATION_SPEED, WALK_ANIMATION_SCALE_FACTOR);
            poseHeldItemArmsIfStill();
        }
        this.idleAnimation.apply(golem.idleAnimationState, ageInTicks);
        this.interactionGetItem.apply(golem.interactionGetItemAnimationState, ageInTicks);
        this.interactionGetNoItem.apply(golem.interactionGetNoItemAnimationState, ageInTicks);
        this.interactionDropItem.apply(golem.interactionDropItemAnimationState, ageInTicks);
        this.interactionDropNoItem.apply(golem.interactionDropNoItemAnimationState, ageInTicks);
    }

    private void poseHeldItemArmsIfStill() {
        this.rightArm.xRot = Math.min(this.rightArm.xRot, -0.87266463F);
        this.leftArm.xRot = Math.min(this.leftArm.xRot, -0.87266463F);
        this.rightArm.yRot = Math.min(this.rightArm.yRot, -0.1134464F);
        this.leftArm.yRot = Math.max(this.leftArm.yRot, 0.1134464F);
        this.rightArm.zRot = Math.min(this.rightArm.zRot, -0.064577185F);
        this.leftArm.zRot = Math.max(this.leftArm.zRot, 0.064577185F);
    }
}
