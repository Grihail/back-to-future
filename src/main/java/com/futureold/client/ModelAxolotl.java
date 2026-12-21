package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.BabyAxolotlAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityAxolotl;

/** Axolotl models, adult and baby, with their poses and animations. */
public class ModelAxolotl extends ModelBase {

    private static final float SWIMMING_LEG_XROT = 1.8849558F;
    private static final float MAX_WALK_ANIMATION_SPEED = 15.0F;
    private static final float WALK_ANIMATION_SCALE_FACTOR = 30.0F;

    private final boolean baby;
    private final ModelPart mesh;
    private ModelPart tail;
    private ModelPart leftHindLeg;
    private ModelPart rightHindLeg;
    private ModelPart leftFrontLeg;
    private ModelPart rightFrontLeg;
    private ModelPart body;
    private ModelPart head;
    private ModelPart topGills;
    private ModelPart leftGills;
    private ModelPart rightGills;
    private KeyframeAnimation walkAnimation;
    private KeyframeAnimation walkUnderwaterAnimation;
    private KeyframeAnimation swimAnimation;
    private KeyframeAnimation idleOnGroundAnimation;
    private KeyframeAnimation idleOnGroundUnderWaterAnimation;
    private KeyframeAnimation idleUnderWaterAnimation;
    private KeyframeAnimation playDeadAnimation;
    private float partialTicks;

    public ModelAxolotl(boolean baby) {
        this.baby = baby;
        this.textureWidth = baby ? 32 : 64;
        this.textureHeight = baby ? 32 : 64;
        this.mesh = new ModelPart(this);
        if (baby) {
            createBabyLayer();
            this.swimAnimation = BabyAxolotlAnimation.BABY_AXOLOTL_SWIM.bake(this.mesh);
            this.walkAnimation = BabyAxolotlAnimation.AXOLOTL_WALK_FLOOR.bake(this.mesh);
            this.walkUnderwaterAnimation = BabyAxolotlAnimation.WALK_FLOOR_UNDERWATER.bake(this.mesh);
            this.idleUnderWaterAnimation = BabyAxolotlAnimation.IDLE_UNDERWATER.bake(this.mesh);
            this.idleOnGroundUnderWaterAnimation = BabyAxolotlAnimation.IDLE_FLOOR_UNDERWATER.bake(this.mesh);
            this.idleOnGroundAnimation = BabyAxolotlAnimation.BABY_AXOLOTL_IDLE_FLOOR.bake(this.mesh);
            this.playDeadAnimation = BabyAxolotlAnimation.BABY_AXOLOTL_PLAY_DEAD.bake(this.mesh);
        } else {
            createAdultLayer();
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** AdultAxolotlModel.createBodyLayer. */
    private void createAdultLayer() {
        float fudge = 0.001F;
        this.body = this.mesh.child(
            "body",
            part().box(0, 11, -4.0F, -2.0F, -9.0F, 8, 4, 10)
                .box(2, 17, 0.0F, -3.0F, -8.0F, 0, 5, 9)
                .pose(0.0F, 19.5F, 5.0F));
        this.head = this.body.child(
            "head",
            part().box(0, 1, -4.0F, -3.0F, -5.0F, 8, 5, 5, fudge)
                .pose(0.0F, 0.0F, -9.0F));
        this.topGills = this.head.child(
            "top_gills",
            part().box(3, 37, -4.0F, -3.0F, 0.0F, 8, 3, 0, fudge)
                .pose(0.0F, -3.0F, -1.0F));
        this.leftGills = this.head.child(
            "left_gills",
            part().box(0, 40, -3.0F, -5.0F, 0.0F, 3, 7, 0, fudge)
                .pose(-4.0F, 0.0F, -1.0F));
        this.rightGills = this.head.child(
            "right_gills",
            part().box(11, 40, 0.0F, -5.0F, 0.0F, 3, 7, 0, fudge)
                .pose(4.0F, 0.0F, -1.0F));
        this.rightHindLeg = this.body.child(
            "right_hind_leg",
            part().box(2, 13, -2.0F, 0.0F, 0.0F, 3, 5, 0, fudge)
                .pose(-3.5F, 1.0F, -1.0F));
        this.leftHindLeg = this.body.child(
            "left_hind_leg",
            part().box(2, 13, -1.0F, 0.0F, 0.0F, 3, 5, 0, fudge)
                .pose(3.5F, 1.0F, -1.0F));
        this.rightFrontLeg = this.body.child(
            "right_front_leg",
            part().box(2, 13, -2.0F, 0.0F, 0.0F, 3, 5, 0, fudge)
                .pose(-3.5F, 1.0F, -8.0F));
        this.leftFrontLeg = this.body.child(
            "left_front_leg",
            part().box(2, 13, -1.0F, 0.0F, 0.0F, 3, 5, 0, fudge)
                .pose(3.5F, 1.0F, -8.0F));
        this.tail = this.body.child(
            "tail",
            part().box(2, 19, 0.0F, -3.0F, 0.0F, 0, 5, 12)
                .pose(0.0F, 0.0F, 1.0F));
    }

    /** BabyAxolotlModel.createBodyLayer. */
    private void createBabyLayer() {
        ModelPart root = this.mesh.child("root", part().pose(0.0F, 24.0F, 0.0F));
        ModelPart body = root.child(
            "body",
            part().box(0, 0, -2.0F, -0.75F, -2.75F, 4, 2, 6)
                .box(0, 12, 0.0F, -1.75F, -2.75F, 0, 3, 5)
                .pose(0.0F, -1.25F, 1.75F));
        body.child(
            "right_front_leg",
            part().box(20, 16, -3.0F, 0.0F, -0.5F, 3, 0, 1)
                .pose(-2.0F, 0.25F, -1.25F));
        ModelPart rightLeg = body
            .child("right_hind_leg", part().pose(-2.0F, 0.25F, 1.75F, 0.0F, 1.5708F, 1.5708F));
        rightLeg.child(
            "right_leg_r1",
            part().box(20, 14, 0.0F, 0.0F, -0.5F, 3, 0, 1)
                .pose(0.0F, 0.0F, 0.0F, -1.5708F, 0.0F, 1.5708F));
        body.child(
            "left_front_leg",
            part().box(20, 13, 0.0F, 0.0F, -0.5F, 3, 0, 1)
                .pose(2.0F, 0.25F, -1.25F));
        body.child(
            "left_hind_leg",
            part().box(20, 14, 0.0F, 0.0F, -0.5F, 3, 0, 1)
                .pose(2.0F, 0.25F, 1.75F));
        body.child(
            "tail",
            part().box(10, 9, 0.0F, -1.5F, -1.0F, 0, 3, 8)
                .pose(0.0F, -0.25F, 3.25F));
        ModelPart head = body.child(
            "head",
            part().box(0, 8, -3.0F, -2.0F, -4.0F, 6, 3, 4)
                .pose(0.0F, 0.25F, -2.75F));
        head.child(
            "left_gills",
            part().box(20, 8, 0.0F, -3.5F, 0.0F, 3, 5, 0)
                .pose(3.0F, -0.5F, -2.0F));
        head.child(
            "right_gills",
            part().box(20, 3, -3.0F, -3.5F, 0.0F, 3, 5, 0)
                .pose(-3.0F, -0.5F, -2.0F));
        head.child(
            "top_gills",
            part().box(20, 0, -3.0F, -3.0F, 0.0F, 6, 3, 0)
                .pose(0.0F, -2.0F, -2.0F));
    }

    @Override
    public void setLivingAnimations(EntityLivingBase entity, float limbSwing, float limbSwingAmount,
        float partialTicks) {
        this.partialTicks = partialTicks;
    }

    /** setupAnim (AxolotlRenderer's state), then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        EntityAxolotl axolotl = (EntityAxolotl) entity;
        this.mesh.resetPoseAll();
        if (this.baby) {
            setupBabyAnim(axolotl, limbSwing, limbSwingAmount, ageInTicks);
        } else {
            setupAdultAnim(axolotl, ageInTicks, headYaw, headPitch);
        }
        this.mesh.render(scale);
    }

    /** BabyAxolotlModel.setupAnim. */
    private void setupBabyAnim(EntityAxolotl a, float limbSwing, float limbSwingAmount, float ageInTicks) {
        if (a.walkAnimationState.isStarted()) {
            this.walkAnimation
                .applyWalk(limbSwing, limbSwingAmount, MAX_WALK_ANIMATION_SPEED, WALK_ANIMATION_SCALE_FACTOR);
        }
        this.swimAnimation.apply(a.swimAnimationState, ageInTicks);
        this.walkUnderwaterAnimation.apply(a.walkAnimationState, ageInTicks);
        this.idleOnGroundAnimation.apply(a.idleOnGroundAnimationState, ageInTicks);
        this.idleUnderWaterAnimation.apply(a.idleUnderWaterAnimationState, ageInTicks);
        this.idleOnGroundUnderWaterAnimation.apply(a.idleUnderWaterOnGroundAnimationState, ageInTicks);
        this.playDeadAnimation.apply(a.playDeadAnimationState, ageInTicks);
    }

    /** AdultAxolotlModel.setupAnim. */
    private void setupAdultAnim(EntityAxolotl a, float ageInTicks, float yRot, float xRot) {
        float p = this.partialTicks;
        float playingDeadFactor = a.playingDeadAnimator.getFactor(p);
        float inWaterFactor = a.inWaterAnimator.getFactor(p);
        float onGroundFactor = a.onGroundAnimator.getFactor(p);
        float movingFactor = a.movingAnimator.getFactor(p);
        float notMovingFactor = 1.0F - movingFactor;
        float mirroredLegsFactor = 1.0F - Math.min(onGroundFactor, movingFactor);
        this.body.yRot += yRot * (float) (Math.PI / 180.0D);
        setupSwimmingAnimation(ageInTicks, xRot, Math.min(movingFactor, inWaterFactor));
        setupWaterHoveringAnimation(ageInTicks, Math.min(notMovingFactor, inWaterFactor));
        setupGroundCrawlingAnimation(ageInTicks, Math.min(movingFactor, onGroundFactor));
        setupLayStillOnGroundAnimation(ageInTicks, Math.min(notMovingFactor, onGroundFactor));
        setupPlayDeadAnimation(playingDeadFactor);
        applyMirrorLegRotations(mirroredLegsFactor);
    }

    private void setupLayStillOnGroundAnimation(float ageInTicks, float factor) {
        if (factor <= 1.0E-5F) {
            return;
        }
        float animMoveSpeed = ageInTicks * 0.09F;
        float sineSway = MathHelper.sin(animMoveSpeed);
        float cosineSway = MathHelper.cos(animMoveSpeed);
        float movement = sineSway * sineSway - 2.0F * sineSway;
        float movement2 = cosineSway * cosineSway - 3.0F * sineSway;
        this.head.xRot += -0.09F * movement * factor;
        this.head.zRot += -0.2F * factor;
        this.tail.yRot += (-0.1F + 0.1F * movement) * factor;
        float gillAngle = (0.6F + 0.05F * movement2) * factor;
        this.topGills.xRot += gillAngle;
        this.leftGills.yRot -= gillAngle;
        this.rightGills.yRot += gillAngle;
        this.leftHindLeg.xRot += 1.1F * factor;
        this.leftHindLeg.yRot += 1.0F * factor;
        this.leftFrontLeg.xRot += 0.8F * factor;
        this.leftFrontLeg.yRot += 2.3F * factor;
        this.leftFrontLeg.zRot -= 0.5F * factor;
    }

    private void setupGroundCrawlingAnimation(float ageInTicks, float factor) {
        if (factor <= 1.0E-5F) {
            return;
        }
        float animMoveSpeed = ageInTicks * 0.11F;
        float cosineSway = MathHelper.cos(animMoveSpeed);
        float hindLegYRotSway = (cosineSway * cosineSway - 2.0F * cosineSway) / 5.0F;
        float frontLegYRotSway = 0.7F * cosineSway;
        float headAndTailYRot = 0.09F * cosineSway * factor;
        this.head.yRot += headAndTailYRot;
        this.tail.yRot += headAndTailYRot;
        float gillAngle = (0.6F - 0.08F * (cosineSway * cosineSway + 2.0F * MathHelper.sin(animMoveSpeed))) * factor;
        this.topGills.xRot += gillAngle;
        this.leftGills.yRot -= gillAngle;
        this.rightGills.yRot += gillAngle;
        float hindLegXRot = 0.9424779F * factor;
        float frontLegXRot = 1.0995574F * factor;
        this.leftHindLeg.xRot += hindLegXRot;
        this.leftHindLeg.yRot += (1.5F - hindLegYRotSway) * factor;
        this.leftHindLeg.zRot += -0.1F * factor;
        this.leftFrontLeg.xRot += frontLegXRot;
        this.leftFrontLeg.yRot += ((float) (Math.PI / 2) - frontLegYRotSway) * factor;
        this.rightHindLeg.xRot += hindLegXRot;
        this.rightHindLeg.yRot += (-1.0F - hindLegYRotSway) * factor;
        this.rightFrontLeg.xRot += frontLegXRot;
        this.rightFrontLeg.yRot += ((float) (-Math.PI / 2) - frontLegYRotSway) * factor;
    }

    private void setupWaterHoveringAnimation(float ageInTicks, float factor) {
        if (factor <= 1.0E-5F) {
            return;
        }
        float animMoveSpeed = ageInTicks * 0.075F;
        float cosineSway = MathHelper.cos(animMoveSpeed);
        float sineSway = MathHelper.sin(animMoveSpeed) * 0.15F;
        float bodyXRot = (-0.15F + 0.075F * cosineSway) * factor;
        this.body.xRot += bodyXRot;
        this.body.y -= sineSway * factor;
        this.head.xRot -= bodyXRot;
        this.topGills.xRot += 0.2F * cosineSway * factor;
        float gillYRot = (-0.3F * cosineSway - 0.19F) * factor;
        this.leftGills.yRot += gillYRot;
        this.rightGills.yRot -= gillYRot;
        this.leftHindLeg.xRot += ((float) (Math.PI * 3.0D / 4.0D) - cosineSway * 0.11F) * factor;
        this.leftHindLeg.yRot += 0.47123894F * factor;
        this.leftHindLeg.zRot += 1.7278761F * factor;
        this.leftFrontLeg.xRot += ((float) (Math.PI / 4) - cosineSway * 0.2F) * factor;
        this.leftFrontLeg.yRot += 2.042035F * factor;
        this.tail.yRot += 0.5F * cosineSway * factor;
    }

    private void setupSwimmingAnimation(float ageInTicks, float xRot, float factor) {
        if (factor <= 1.0E-5F) {
            return;
        }
        float animMoveSpeed = ageInTicks * 0.33F;
        float sineSway = MathHelper.sin(animMoveSpeed);
        float cosineSway = MathHelper.cos(animMoveSpeed);
        float bodySway = 0.13F * sineSway;
        this.body.xRot += (xRot * (float) (Math.PI / 180.0D) + bodySway) * factor;
        this.head.xRot -= bodySway * 1.8F * factor;
        this.body.y -= 0.45F * cosineSway * factor;
        this.topGills.xRot += (-0.5F * sineSway - 0.8F) * factor;
        float gillYRot = (0.3F * sineSway + 0.9F) * factor;
        this.leftGills.yRot += gillYRot;
        this.rightGills.yRot -= gillYRot;
        this.tail.yRot += 0.3F * MathHelper.cos(animMoveSpeed * 0.9F) * factor;
        this.leftHindLeg.xRot += SWIMMING_LEG_XROT * factor;
        this.leftHindLeg.yRot += -0.4F * sineSway * factor;
        this.leftHindLeg.zRot += (float) (Math.PI / 2) * factor;
        this.leftFrontLeg.xRot += SWIMMING_LEG_XROT * factor;
        this.leftFrontLeg.yRot += (-0.2F * cosineSway - 0.1F) * factor;
        this.leftFrontLeg.zRot += (float) (Math.PI / 2) * factor;
    }

    private void setupPlayDeadAnimation(float factor) {
        if (factor <= 1.0E-5F) {
            return;
        }
        this.leftHindLeg.xRot += 1.4137167F * factor;
        this.leftHindLeg.yRot += 1.0995574F * factor;
        this.leftHindLeg.zRot += (float) (Math.PI / 4) * factor;
        this.leftFrontLeg.xRot += (float) (Math.PI / 4) * factor;
        this.leftFrontLeg.yRot += 2.042035F * factor;
        this.body.xRot += -0.15F * factor;
        this.body.zRot += 0.35F * factor;
    }

    private void applyMirrorLegRotations(float factor) {
        if (factor <= 1.0E-5F) {
            return;
        }
        this.rightHindLeg.xRot += this.leftHindLeg.xRot * factor;
        this.rightHindLeg.yRot += -this.leftHindLeg.yRot * factor;
        this.rightHindLeg.zRot += -this.leftHindLeg.zRot * factor;
        this.rightFrontLeg.xRot += this.leftFrontLeg.xRot * factor;
        this.rightFrontLeg.yRot += -this.leftFrontLeg.yRot * factor;
        this.rightFrontLeg.zRot += -this.leftFrontLeg.zRot * factor;
    }
}
