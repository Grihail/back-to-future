package com.futureold.client;

import java.util.Set;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.client.anim.WardenAnimation;
import com.futureold.entity.EntityWarden;

/** Warden model with its keyframe animations; {@code keep} names the parts of a glowing layer, null for all. */
final class ModelWarden extends ModelBase {

    private final Set<String> keep;
    private final ModelPart mesh;
    private final ModelPart body, head, rightTendril, leftTendril, leftLeg, leftArm, rightArm, rightLeg;
    private final KeyframeAnimation attackAnimation, sonicBoomAnimation, diggingAnimation, emergeAnimation,
        roarAnimation, sniffAnimation;

    ModelWarden(Set<String> keep) {
        this.keep = keep;
        this.textureWidth = 128;
        this.textureHeight = 128;
        this.mesh = new ModelPart(this);
        ModelPart bone = this.mesh.child("bone", new ModelPart(this).pose(0.0F, 24.0F, 0.0F));
        this.body = bone.child("body", part("body").pose(0.0F, -21.0F, 0.0F));
        if (has("body")) {
            this.body.box(0, 0, -9.0F, -13.0F, -4.0F, 18, 21, 11);
        }
        ModelPart rightRibcage = this.body.child("right_ribcage", new ModelPart(this).pose(-7.0F, -2.0F, -4.0F));
        if (has("right_ribcage")) {
            rightRibcage.box(90, 11, -2.0F, -11.0F, -0.1F, 9, 21, 0);
        }
        ModelPart leftRibcage = this.body.child("left_ribcage", new ModelPart(this).pose(7.0F, -2.0F, -4.0F));
        if (has("left_ribcage")) {
            leftRibcage.boxMirrored(90, 11, -7.0F, -11.0F, -0.1F, 9, 21, 0);
        }
        this.head = this.body.child("head", new ModelPart(this).pose(0.0F, -13.0F, 0.0F));
        if (has("head")) {
            this.head.box(0, 32, -8.0F, -16.0F, -5.0F, 16, 16, 10);
        }
        this.rightTendril = this.head.child("right_tendril", new ModelPart(this).pose(-8.0F, -12.0F, 0.0F));
        if (has("right_tendril")) {
            this.rightTendril.box(52, 32, -16.0F, -13.0F, 0.0F, 16, 16, 0);
        }
        this.leftTendril = this.head.child("left_tendril", new ModelPart(this).pose(8.0F, -12.0F, 0.0F));
        if (has("left_tendril")) {
            this.leftTendril.box(58, 0, 0.0F, -13.0F, 0.0F, 16, 16, 0);
        }
        this.rightArm = this.body.child("right_arm", new ModelPart(this).pose(-13.0F, -13.0F, 1.0F));
        if (has("right_arm")) {
            this.rightArm.box(44, 50, -4.0F, 0.0F, -4.0F, 8, 28, 8);
        }
        this.leftArm = this.body.child("left_arm", new ModelPart(this).pose(13.0F, -13.0F, 1.0F));
        if (has("left_arm")) {
            this.leftArm.box(0, 58, -4.0F, 0.0F, -4.0F, 8, 28, 8);
        }
        this.rightLeg = bone.child("right_leg", new ModelPart(this).pose(-5.9F, -13.0F, 0.0F));
        if (has("right_leg")) {
            this.rightLeg.box(76, 48, -3.1F, 0.0F, -3.0F, 6, 13, 6);
        }
        this.leftLeg = bone.child("left_leg", new ModelPart(this).pose(5.9F, -13.0F, 0.0F));
        if (has("left_leg")) {
            this.leftLeg.box(76, 76, -2.9F, 0.0F, -3.0F, 6, 13, 6);
        }
        this.attackAnimation = WardenAnimation.WARDEN_ATTACK.bake(this.mesh);
        this.sonicBoomAnimation = WardenAnimation.WARDEN_SONIC_BOOM.bake(this.mesh);
        this.diggingAnimation = WardenAnimation.WARDEN_DIG.bake(this.mesh);
        this.emergeAnimation = WardenAnimation.WARDEN_EMERGE.bake(this.mesh);
        this.roarAnimation = WardenAnimation.WARDEN_ROAR.bake(this.mesh);
        this.sniffAnimation = WardenAnimation.WARDEN_SNIFF.bake(this.mesh);
    }

    private boolean has(String part) {
        return this.keep == null || this.keep.contains(part);
    }

    private ModelPart part(String name) {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        EntityWarden warden = (EntityWarden) entity;
        this.mesh.resetPoseAll();
        // setupAnim
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        animateWalk(limbSwing, limbSwingAmount);
        animateIdlePose(ageInTicks);
        float partial = ageInTicks - entity.ticksExisted;
        float tendrilXRot = warden.getTendrilAnimation(partial)
            * (float) (Math.cos(ageInTicks * 2.25D) * Math.PI * 0.1F);
        this.leftTendril.xRot = tendrilXRot;
        this.rightTendril.xRot = -tendrilXRot;
        this.attackAnimation.apply(warden.attackAnimationState, ageInTicks);
        this.sonicBoomAnimation.apply(warden.sonicBoomAnimationState, ageInTicks);
        this.diggingAnimation.apply(warden.diggingAnimationState, ageInTicks);
        this.emergeAnimation.apply(warden.emergeAnimationState, ageInTicks);
        this.roarAnimation.apply(warden.roarAnimationState, ageInTicks);
        this.sniffAnimation.apply(warden.sniffAnimationState, ageInTicks);
        this.mesh.render(scale);
    }

    private void animateIdlePose(float ageInTicks) {
        float scaledAge = ageInTicks * 0.1F;
        float cos = MathHelper.cos(scaledAge);
        float sin = MathHelper.sin(scaledAge);
        this.head.zRot += 0.06F * cos;
        this.head.xRot += 0.06F * sin;
        this.body.zRot += 0.025F * sin;
        this.body.xRot += 0.025F * cos;
    }

    private void animateWalk(float animationPos, float animationSpeed) {
        float speedModifier = Math.min(0.5F, 3.0F * animationSpeed);
        float adjustedPos = animationPos * 0.8662F;
        float cos = MathHelper.cos(adjustedPos);
        float sin = MathHelper.sin(adjustedPos);
        float speedModifierWithMin = Math.min(0.35F, speedModifier);
        this.head.zRot += 0.3F * sin * speedModifier;
        this.head.xRot = this.head.xRot
            + 1.2F * MathHelper.cos(adjustedPos + (float) (Math.PI / 2)) * speedModifierWithMin;
        this.body.zRot = 0.1F * sin * speedModifier;
        this.body.xRot = 1.0F * cos * speedModifierWithMin;
        this.leftLeg.xRot = 1.0F * cos * speedModifier;
        this.rightLeg.xRot = 1.0F * MathHelper.cos(adjustedPos + (float) Math.PI) * speedModifier;
        this.leftArm.xRot = -(0.8F * cos * speedModifier);
        this.leftArm.zRot = 0.0F;
        this.rightArm.xRot = -(0.8F * sin * speedModifier);
        this.rightArm.zRot = 0.0F;
        // resetArmPoses
        this.leftArm.yRot = 0.0F;
        this.leftArm.z = 1.0F;
        this.leftArm.x = 13.0F;
        this.leftArm.y = -13.0F;
        this.rightArm.yRot = 0.0F;
        this.rightArm.z = 1.0F;
        this.rightArm.x = -13.0F;
        this.rightArm.y = -13.0F;
    }
}
