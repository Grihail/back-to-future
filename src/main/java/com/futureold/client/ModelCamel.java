package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.AnimationDefinition;
import com.futureold.client.anim.CamelAnimation;
import com.futureold.client.anim.CamelBabyAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityCamel;

/** Camel model: adult, baby and saddle layers with walk, sit, stand and dash animations. */
public class ModelCamel extends ModelBase {

    public enum Kind {
        ADULT,
        BABY,
        SADDLE
    }

    private static final float MAX_WALK_ANIMATION_SPEED = 2.0F;
    private static final float WALK_ANIMATION_SCALE_FACTOR = 2.5F;

    private final Kind kind;
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart reins;
    private final KeyframeAnimation walkAnimation;
    private final KeyframeAnimation sitAnimation;
    private final KeyframeAnimation sitPoseAnimation;
    private final KeyframeAnimation standupAnimation;
    private final KeyframeAnimation idleAnimation;
    private final KeyframeAnimation dashAnimation;

    public ModelCamel(Kind kind) {
        this.kind = kind;
        boolean baby = kind == Kind.BABY;
        this.textureWidth = baby ? 64 : 128;
        this.textureHeight = baby ? 64 : 128;
        this.root = new ModelPart(this);
        ModelPart body;
        if (baby) {
            // BabyCamelModel.createBodyLayer
            body = this.root.child("body", part().box(0, 14, -4.5F, -4.0F, -8.0F, 9, 8, 16).pose(0.0F, 7.0F, 0.0F));
            body.child("tail", part().box(50, 38, -1.5F, -0.5F, 0.0F, 3, 9, 0).pose(0.0F, -1.5F, 8.05F));
            this.head = body.child(
                "head",
                part().box(20, 0, -2.5F, -3.0F, -7.5F, 5, 5, 7)
                    .box(0, 0, -2.5F, -12.0F, -7.5F, 5, 9, 5)
                    .box(0, 14, -2.5F, -12.0F, -10.5F, 5, 4, 3)
                    .pose(0.0F, 1.0F, -7.5F));
            this.head.child("right_ear", part().box(37, 0, -3.0F, -0.5F, -1.0F, 3, 1, 2).pose(-2.5F, -11.0F, -4.0F));
            this.head.child("left_ear", part().box(47, 0, 0.0F, -0.5F, -1.0F, 3, 1, 2).pose(2.5F, -11.0F, -4.0F));
            this.root.child("right_front_leg", part().box(36, 14, -1.5F, -0.5F, -1.5F, 3, 13, 3).pose(-3.0F, 11.5F, -5.5F));
            this.root.child("left_front_leg", part().box(48, 14, -1.5F, -0.5F, -1.5F, 3, 13, 3).pose(3.0F, 11.5F, -5.5F));
            this.root.child("left_hind_leg", part().box(12, 38, -1.5F, -0.5F, -1.5F, 3, 13, 3).pose(3.0F, 11.5F, 5.5F));
            this.root.child("right_hind_leg", part().box(0, 38, -1.5F, -0.5F, -1.5F, 3, 13, 3).pose(-3.0F, 11.5F, 5.5F));
            this.reins = null;
        } else {
            // AdultCamelModel.createBodyMesh
            body = this.root.child("body", part().box(0, 25, -7.5F, -12.0F, -23.5F, 15, 12, 27).pose(0.0F, 4.0F, 9.5F));
            body.child("hump", part().box(74, 0, -4.5F, -5.0F, -5.5F, 9, 5, 11).pose(0.0F, -12.0F, -10.0F));
            body.child("tail", part().box(122, 0, -1.5F, 0.0F, 0.0F, 3, 14, 0).pose(0.0F, -9.0F, 3.5F));
            this.head = body.child(
                "head",
                part().box(60, 24, -3.5F, -7.0F, -15.0F, 7, 8, 19)
                    .box(21, 0, -3.5F, -21.0F, -15.0F, 7, 14, 7)
                    .box(50, 0, -2.5F, -21.0F, -21.0F, 5, 5, 6)
                    .pose(0.0F, -3.0F, -19.5F));
            this.head.child("left_ear", part().box(45, 0, -0.5F, 0.5F, -1.0F, 3, 1, 2).pose(2.5F, -21.0F, -9.5F));
            this.head.child("right_ear", part().box(67, 0, -2.5F, 0.5F, -1.0F, 3, 1, 2).pose(-2.5F, -21.0F, -9.5F));
            this.root.child("left_hind_leg", part().box(58, 16, -2.5F, 2.0F, -2.5F, 5, 21, 5).pose(4.9F, 1.0F, 9.5F));
            this.root.child("right_hind_leg", part().box(94, 16, -2.5F, 2.0F, -2.5F, 5, 21, 5).pose(-4.9F, 1.0F, 9.5F));
            this.root.child("left_front_leg", part().box(0, 0, -2.5F, 2.0F, -2.5F, 5, 21, 5).pose(4.9F, 1.0F, -10.5F));
            this.root.child("right_front_leg", part().box(0, 26, -2.5F, 2.0F, -2.5F, 5, 21, 5).pose(-4.9F, 1.0F, -10.5F));
            if (kind == Kind.SADDLE) {
                // CamelSaddleModel.createSaddleLayer
                float g = 0.05F;
                body.child(
                    "saddle",
                    part().box(74, 64, -4.5F, -17.0F, -15.5F, 9, 5, 11, g)
                        .box(92, 114, -3.5F, -20.0F, -15.5F, 7, 3, 11, g)
                        .box(0, 89, -7.5F, -12.0F, -23.5F, 15, 12, 27, g)
                        .pose(0.0F, 0.0F, 0.0F));
                this.reins = this.head.child(
                    "reins",
                    part().box(98, 42, 3.51F, -18.0F, -17.0F, 0, 7, 15)
                        .box(84, 57, -3.5F, -18.0F, -2.0F, 7, 7, 0)
                        .box(98, 42, -3.51F, -18.0F, -17.0F, 0, 7, 15)
                        .pose(0.0F, 0.0F, 0.0F));
                this.head.child(
                    "bridle",
                    part().box(60, 87, -3.5F, -7.0F, -15.0F, 7, 8, 19, g)
                        .box(21, 64, -3.5F, -21.0F, -15.0F, 7, 14, 7, g)
                        .box(50, 64, -2.5F, -21.0F, -21.0F, 5, 5, 6, g)
                        .box(74, 70, 2.5F, -19.0F, -18.0F, 1, 2, 2)
                        .boxMirrored(74, 70, -3.5F, -19.0F, -18.0F, 1, 2, 2)
                        .pose(0.0F, 0.0F, 0.0F));
            } else {
                this.reins = null;
            }
        }
        this.walkAnimation = bake(baby ? CamelBabyAnimation.CAMEL_BABY_WALK : CamelAnimation.CAMEL_WALK);
        this.sitAnimation = bake(baby ? CamelBabyAnimation.CAMEL_BABY_SIT : CamelAnimation.CAMEL_SIT);
        this.sitPoseAnimation = bake(baby ? CamelBabyAnimation.CAMEL_BABY_SIT_POSE : CamelAnimation.CAMEL_SIT_POSE);
        this.standupAnimation = bake(baby ? CamelBabyAnimation.CAMEL_BABY_STANDUP : CamelAnimation.CAMEL_STANDUP);
        this.idleAnimation = bake(baby ? CamelBabyAnimation.CAMEL_BABY_IDLE : CamelAnimation.CAMEL_IDLE);
        this.dashAnimation = bake(baby ? CamelBabyAnimation.CAMEL_BABY_DASH : CamelAnimation.CAMEL_DASH);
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
        if (entity instanceof EntityCamel) {
            EntityCamel camel = (EntityCamel) entity;
            float partial = ageInTicks - camel.ticksExisted;
            // CamelRenderer.getJumpCooldown
            float jumpCooldown = Math.max(camel.getJumpCooldown() - partial, 0.0F);
            applyHeadRotation(jumpCooldown, headYaw, headPitch);
// 1.7.10 already scales a baby's limb swing, so pass it as is
            this.walkAnimation.applyWalk(
                limbSwing,
                Math.min(limbSwingAmount, 1.0F),
                MAX_WALK_ANIMATION_SPEED,
                WALK_ANIMATION_SCALE_FACTOR);
            this.sitAnimation.apply(camel.sitAnimationState, ageInTicks);
            this.sitPoseAnimation.apply(camel.sitPoseAnimationState, ageInTicks);
            this.standupAnimation.apply(camel.sitUpAnimationState, ageInTicks);
            this.idleAnimation.apply(camel.idleAnimationState, ageInTicks);
            this.dashAnimation.apply(camel.dashAnimationState, ageInTicks);
            if (this.reins != null) {
                this.reins.visible = camel.riddenByEntity != null;
            }
        }
        this.root.render(scale);
    }

    /** applyHeadRotation. */
    private void applyHeadRotation(float jumpCooldown, float yRot, float xRot) {
        yRot = MathHelper.clamp_float(yRot, -30.0F, 30.0F);
        xRot = MathHelper.clamp_float(xRot, -25.0F, 45.0F);
        if (jumpCooldown > 0.0F) {
            float headRotation = 45.0F * jumpCooldown / EntityCamel.DASH_COOLDOWN_TICKS;
            xRot = MathHelper.clamp_float(xRot + headRotation, -25.0F, 70.0F);
        }
        this.head.yRot = yRot * (float) (Math.PI / 180.0D);
        this.head.xRot = xRot * (float) (Math.PI / 180.0D);
    }
}
