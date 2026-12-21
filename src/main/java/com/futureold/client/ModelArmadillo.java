package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.AnimationDefinition;
import com.futureold.client.anim.ArmadilloAnimation;
import com.futureold.client.anim.BabyArmadilloAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityArmadillo;

/** Armadillo models, adult and baby: head look, walk, and the roll up, roll out and peek animations. */
public class ModelArmadillo extends ModelBase {

    private static final float MAX_DOWN_HEAD_ROTATION_EXTENT = 25.0F;
    private static final float MAX_UP_HEAD_ROTATION_EXTENT = 22.5F;
    private static final float MAX_WALK_ANIMATION_SPEED = 16.5F;
    private static final float WALK_ANIMATION_SCALE_FACTOR = 2.5F;

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart cube;
    private final ModelPart head;
    private final ModelPart tail;
    private final KeyframeAnimation walkAnimation;
    private final KeyframeAnimation rollOutAnimation;
    private final KeyframeAnimation rollUpAnimation;
    private final KeyframeAnimation peekAnimation;

    public ModelArmadillo(boolean baby) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (baby) {
            // BabyArmadilloModel.createBodyLayer
            this.body = this.root.child(
                "body",
                part().box(0, 0, -2.5F, -2.0F, -3.5F, 5, 4, 7, 0.3F)
                    .box(0, 11, -2.5F, -2.0F, -3.0F, 5, 4, 6)
                    .pose(0.0F, 20.0F, 0.5F));
            this.tail = this.body.child("tail", part().pose(0.0F, 0.0F, 3.4F));
            this.tail.child(
                "right_ear_cube",
                part().box(22, 11, -0.5F, -0.5F, -2.0F, 1, 1, 4)
                    .pose(0.0F, 1.5F, 1.0F, -1.0472F, 0.0F, 0.0F));
            this.head = this.body.child("head", part().pose(0.0F, 0.0F, -3.2F));
            ModelPart headGroup = this.head.child(
                "head_cube",
                part().box(20, 17, -1.0F, -2.0F, -4.0F, 2, 2, 4)
                    .pose(0.0F, 0.0F, 0.0F, 0.7417649F, 0.0F, 0.0F));
            headGroup.child(
                "right_ear",
                part().boxMirrored(28, 8, -1.8F, -2.0F, 0.0F, 2, 3, 0)
                    .pose(-1.0F, -2.0F, -0.3F, -0.4363F, -0.1134F, 0.0524F));
            headGroup.child(
                "left_ear",
                part().box(28, 8, -0.2F, -2.0F, 0.0F, 2, 3, 0)
                    .pose(1.0F, -2.0F, -0.3F, -0.4363F, 0.1134F, -0.0524F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().boxMirrored(20, 27, -1.0F, 0.0F, -1.0F, 2, 2, 2)
                    .pose(-1.5F, 22.0F, 2.5F));
            this.leftHindLeg = this.root
                .child("left_hind_leg", part().box(20, 27, -1.0F, 0.0F, -1.0F, 2, 2, 2).pose(1.5F, 22.0F, 2.5F));
            this.root.child("right_front_leg", part().box(20, 23, -1.0F, 0.0F, -1.0F, 2, 2, 2).pose(1.5F, 22.0F, -1.5F));
            this.root.child(
                "left_front_leg",
                part().boxMirrored(24, 0, -1.0F, 0.0F, -1.0F, 2, 2, 2)
                    .pose(-1.5F, 22.0F, -1.5F));
            this.cube = this.root
                .child("cube", part().box(0, 25, -3.0F, -3.0F, -3.0F, 6, 6, 6, 0.3F).pose(0.0F, 20.7F, 0.5F));
        } else {
            // AdultArmadilloModel.createBodyLayer
            this.body = this.root.child(
                "body",
                part().box(0, 20, -4.0F, -7.0F, -10.0F, 8, 8, 12, 0.3F)
                    .box(0, 40, -4.0F, -7.0F, -10.0F, 8, 8, 12, 0.0F)
                    .pose(0.0F, 21.0F, 4.0F));
            this.tail = this.body.child(
                "tail",
                part().box(44, 53, -0.5F, -0.0865F, 0.0933F, 1, 6, 1)
                    .pose(0.0F, -3.0F, 1.0F, 0.5061F, 0.0F, 0.0F));
            this.head = this.body.child("head", part().pose(0.0F, -2.0F, -11.0F));
            this.head.child(
                "head_cube",
                part().box(43, 15, -1.5F, -1.0F, -1.0F, 3, 5, 2)
                    .pose(0.0F, 0.0F, 0.0F, -0.3927F, 0.0F, 0.0F));
            ModelPart rightEar = this.head.child("right_ear", part().pose(-1.0F, -1.0F, 0.0F));
            rightEar.child(
                "right_ear_cube",
                part().box(43, 10, -2.0F, -3.0F, 0.0F, 2, 5, 0)
                    .pose(-0.5F, 0.0F, -0.6F, 0.1886F, -0.3864F, -0.0718F));
            ModelPart leftEar = this.head.child("left_ear", part().pose(1.0F, -2.0F, 0.0F));
            leftEar.child(
                "left_ear_cube",
                part().box(47, 10, 0.0F, -3.0F, 0.0F, 2, 5, 0)
                    .pose(0.5F, 1.0F, -0.6F, 0.1886F, 0.3864F, 0.0718F));
            this.rightHindLeg = this.root
                .child("right_hind_leg", part().box(51, 31, -1.0F, 0.0F, -1.0F, 2, 3, 2).pose(-2.0F, 21.0F, 4.0F));
            this.leftHindLeg = this.root
                .child("left_hind_leg", part().box(42, 31, -1.0F, 0.0F, -1.0F, 2, 3, 2).pose(2.0F, 21.0F, 4.0F));
            this.root.child("right_front_leg", part().box(51, 43, -1.0F, 0.0F, -1.0F, 2, 3, 2).pose(-2.0F, 21.0F, -4.0F));
            this.root.child("left_front_leg", part().box(42, 43, -1.0F, 0.0F, -1.0F, 2, 3, 2).pose(2.0F, 21.0F, -4.0F));
            this.cube = this.root
                .child("cube", part().box(0, 0, -5.0F, -10.0F, -6.0F, 10, 10, 10).pose(0.0F, 24.0F, 0.0F));
        }
        this.walkAnimation = bake(baby ? BabyArmadilloAnimation.ARMADILLO_BABY_WALK : ArmadilloAnimation.ARMADILLO_WALK);
        this.rollOutAnimation = bake(
            baby ? BabyArmadilloAnimation.ARMADILLO_BABY_ROLL_OUT : ArmadilloAnimation.ARMADILLO_ROLL_OUT);
        this.rollUpAnimation = bake(
            baby ? BabyArmadilloAnimation.ARMADILLO_BABY_ROLL_UP : ArmadilloAnimation.ARMADILLO_ROLL_UP);
        this.peekAnimation = bake(baby ? BabyArmadilloAnimation.ARMADILLO_BABY_PEEK : ArmadilloAnimation.ARMADILLO_PEEK);
    }

    private KeyframeAnimation bake(AnimationDefinition definition) {
        return definition.bake(this.root);
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        if (entity instanceof EntityArmadillo) {
            EntityArmadillo armadillo = (EntityArmadillo) entity;
            boolean hiding = armadillo.shouldHideInShell();
            this.body.skipDraw = hiding;
            this.leftHindLeg.visible = !hiding;
            this.rightHindLeg.visible = !hiding;
            this.tail.visible = !hiding;
            this.cube.visible = hiding;
            if (!hiding) {
                this.head.xRot = MathHelper
                    .clamp_float(headPitch, -MAX_UP_HEAD_ROTATION_EXTENT, MAX_DOWN_HEAD_ROTATION_EXTENT)
                    * (float) (Math.PI / 180.0D);
                this.head.yRot = MathHelper.clamp_float(
                    headYaw,
                    -EntityArmadillo.MAX_HEAD_ROTATION_EXTENT,
                    EntityArmadillo.MAX_HEAD_ROTATION_EXTENT) * (float) (Math.PI / 180.0D);
                this.walkAnimation
                    .applyWalk(limbSwing, limbSwingAmount, MAX_WALK_ANIMATION_SPEED, WALK_ANIMATION_SCALE_FACTOR);
            }
            this.rollOutAnimation.apply(armadillo.rollOutAnimationState, ageInTicks);
            this.rollUpAnimation.apply(armadillo.rollUpAnimationState, ageInTicks);
            this.peekAnimation.apply(armadillo.peekAnimationState, ageInTicks);
        }
        this.root.render(scale);
    }
}
