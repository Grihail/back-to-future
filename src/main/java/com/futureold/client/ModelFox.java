package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.FoxBabyAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityFox;

/** 26.3's fox models, adult and baby: walking, crouching, sleeping, sitting and pouncing. */
public class ModelFox extends ModelBase {

    private final boolean baby;
    private final ModelPart root;
    final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    private final ModelPart tail;
    private final KeyframeAnimation babyWalkAnimation;
    private float legMotionPos;
    /** The frame's partial tick (FoxRenderer.extractRenderState's), set by the renderer. */
    float partialTicks;

    public ModelFox(boolean baby) {
        this.baby = baby;
        this.textureWidth = baby ? 32 : 48;
        this.textureHeight = 32;
        this.root = new ModelPart(this);
        if (baby) {
            createBabyLayer();
        } else {
            createAdultLayer();
        }
        this.head = this.root.getChild("head");
        this.body = this.root.getChild("body");
        this.rightHindLeg = this.root.getChild("right_hind_leg");
        this.leftHindLeg = this.root.getChild("left_hind_leg");
        this.rightFrontLeg = this.root.getChild("right_front_leg");
        this.leftFrontLeg = this.root.getChild("left_front_leg");
        this.tail = this.body.getChild("tail");
        this.babyWalkAnimation = baby ? FoxBabyAnimation.FOX_BABY_WALK.bake(this.root) : null;
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** AdultFoxModel.createBodyLayer. */
    private void createAdultLayer() {
        ModelPart head = this.root.child(
            "head",
            part().box(1, 5, -3.0F, -2.0F, -5.0F, 8, 6, 6)
                .pose(-1.0F, 16.5F, -3.0F));
        head.child("right_ear", part().box(8, 1, -3.0F, -4.0F, -4.0F, 2, 2, 1));
        head.child("left_ear", part().box(15, 1, 3.0F, -4.0F, -4.0F, 2, 2, 1));
        head.child("nose", part().box(6, 18, -1.0F, 2.01F, -8.0F, 4, 2, 3));
        ModelPart body = this.root.child(
            "body",
            part().box(24, 15, -3.0F, 3.999F, -3.5F, 6, 11, 6)
                .pose(0.0F, 16.0F, -6.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        float fudge = 0.001F;
        this.root.child(
            "right_hind_leg",
            part().box(13, 24, 2.0F, 0.5F, -1.0F, 2, 6, 2, fudge)
                .pose(-5.0F, 17.5F, 7.0F));
        this.root.child(
            "left_hind_leg",
            part().box(4, 24, 2.0F, 0.5F, -1.0F, 2, 6, 2, fudge)
                .pose(-1.0F, 17.5F, 7.0F));
        this.root.child(
            "right_front_leg",
            part().box(13, 24, 2.0F, 0.5F, -1.0F, 2, 6, 2, fudge)
                .pose(-5.0F, 17.5F, 0.0F));
        this.root.child(
            "left_front_leg",
            part().box(4, 24, 2.0F, 0.5F, -1.0F, 2, 6, 2, fudge)
                .pose(-1.0F, 17.5F, 0.0F));
        body.child(
            "tail",
            part().box(30, 0, 2.0F, 0.0F, -1.0F, 4, 9, 5)
                .pose(-4.0F, 15.0F, -1.0F, -0.05235988F, 0.0F, 0.0F));
    }

    /** BabyFoxModel.createBodyLayer. */
    private void createBabyLayer() {
        ModelPart head = this.root.child(
            "head",
            part().box(0, 0, -3.0F, -2.125F, -5.125F, 6, 5, 5)
                .pose(0.0F, 18.125F, 0.125F));
        head.box(18, 20, -1.0F, 0.875F, -7.125F, 2, 2, 2);
        head.box(22, 8, -3.0F, -4.125F, -4.125F, 2, 2, 1);
        head.box(22, 11, 1.0F, -4.125F, -4.125F, 2, 2, 1);
        this.root.child(
            "right_hind_leg",
            part().box(22, 4, -1.0F, 0.0F, -1.0F, 2, 2, 2)
                .pose(-1.5F, 22.0F, 4.0F));
        this.root.child(
            "left_hind_leg",
            part().box(22, 0, -1.0F, 0.0F, -1.0F, 2, 2, 2)
                .pose(1.5F, 22.0F, 4.0F));
        this.root.child(
            "right_front_leg",
            part().box(22, 4, -1.0F, 0.0F, -1.0F, 2, 2, 2)
                .pose(-1.5F, 22.0F, 0.0F));
        this.root.child(
            "left_front_leg",
            part().box(22, 0, -1.0F, 0.0F, -1.0F, 2, 2, 2)
                .pose(1.5F, 22.0F, 0.0F));
        ModelPart body = this.root.child(
            "body",
            part().box(0, 10, -2.5F, -2.0F, -3.0F, 5, 4, 6)
                .pose(0.0F, 20.0F, 2.0F));
        body.child(
            "tail",
            part().box(0, 20, -1.5F, -1.48F, -1.0F, 3, 3, 6)
                .pose(0.0F, -0.5F, 3.0F));
    }

    /** FoxModel.setupAnim, then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        setupAnim((EntityFox) entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
        this.root.render(scale);
    }

    /** FoxModel.setupAnim (ageScale: LivingEntity.getAgeScale, half for a baby). */
    void setupAnim(EntityFox fox, float walkPos, float walkSpeed, float ageInTicks, float yRot, float xRot) {
        this.root.resetPoseAll();
        float ageScale = fox.isChild() ? 0.5F : 1.0F;
        float crouchAmount = fox.getCrouchAmount(this.partialTicks);
        setWalkingPose(fox, walkPos, walkSpeed);
        if (fox.isCrouching()) {
            setCrouchingPose(crouchAmount, ageScale, ageInTicks);
        } else if (fox.isSleeping()) {
            setSleepingPose();
        } else if (fox.isSitting()) {
            setSittingPose(ageScale);
        }
        if (fox.isPouncing()) {
            setPouncingPose(crouchAmount);
        }
        if (!fox.isSleeping() && !fox.isFaceplanted() && !fox.isCrouching()) {
            this.head.xRot = xRot * (float) (Math.PI / 180.0D);
            this.head.yRot = yRot * (float) (Math.PI / 180.0D);
        }
        if (fox.isSleeping()) {
            this.head.xRot = 0.0F;
            this.head.yRot = (float) (-Math.PI * 2.0D / 3.0D);
            this.head.zRot = MathHelper.cos(ageInTicks * 0.027F) / 22.0F;
        }
        if (fox.isFaceplanted()) {
            this.legMotionPos += 0.67F;
            this.rightHindLeg.xRot = MathHelper.cos(this.legMotionPos * 0.4662F) * 0.1F;
            this.leftHindLeg.xRot = MathHelper.cos(this.legMotionPos * 0.4662F + (float) Math.PI) * 0.1F;
            this.rightFrontLeg.xRot = MathHelper.cos(this.legMotionPos * 0.4662F + (float) Math.PI) * 0.1F;
            this.leftFrontLeg.xRot = MathHelper.cos(this.legMotionPos * 0.4662F) * 0.1F;
        }
    }

    private void setWalkingPose(EntityFox fox, float walkPos, float walkSpeed) {
        this.head.zRot = fox.getHeadRollAngle(this.partialTicks);
        this.rightHindLeg.visible = true;
        this.leftHindLeg.visible = true;
        this.rightFrontLeg.visible = true;
        this.leftFrontLeg.visible = true;
        if (this.baby) {
            // BabyFoxModel: the walk's keyframes (speed factor 1, scale factor 2.5)
            this.babyWalkAnimation.applyWalk(walkPos, walkSpeed, 1.0F, 2.5F);
        } else {
            this.rightHindLeg.xRot = MathHelper.cos(walkPos * 0.6662F) * 1.4F * walkSpeed;
            this.leftHindLeg.xRot = MathHelper.cos(walkPos * 0.6662F + (float) Math.PI) * 1.4F * walkSpeed;
            this.rightFrontLeg.xRot = MathHelper.cos(walkPos * 0.6662F + (float) Math.PI) * 1.4F * walkSpeed;
            this.leftFrontLeg.xRot = MathHelper.cos(walkPos * 0.6662F) * 1.4F * walkSpeed;
        }
    }

    private void setCrouchingPose(float crouchAmount, float ageScale, float ageInTicks) {
        this.body.xRot += 0.10471976F;
        this.head.y = this.head.y + crouchAmount * ageScale;
        float wiggleAmount = MathHelper.cos(ageInTicks) * 0.05F;
        this.body.yRot = wiggleAmount;
        this.rightHindLeg.zRot = wiggleAmount;
        this.leftHindLeg.zRot = wiggleAmount;
        this.rightFrontLeg.zRot = wiggleAmount / 2.0F;
        this.leftFrontLeg.zRot = wiggleAmount / 2.0F;
        if (this.baby) {
            this.body.y = this.body.y + crouchAmount / 6.0F;
        } else {
            this.body.y = this.body.y + crouchAmount;
        }
    }

    private void setSleepingPose() {
        this.rightHindLeg.visible = false;
        this.leftHindLeg.visible = false;
        this.rightFrontLeg.visible = false;
        this.leftFrontLeg.visible = false;
        if (this.baby) {
            this.body.zRot = (float) (-Math.PI / 2);
            this.body.xRot = (float) (-Math.PI / 18);
            this.body.y += 1.5F;
            this.body.z -= 1.5F;
            this.body.x -= 1.5F;
            this.tail.xRot = -2.1816616F;
            this.tail.x -= 0.7F;
            this.tail.z += 0.6F;
            this.tail.y += 0.9F;
            this.head.x -= 2.0F;
            this.head.y += 2.8F;
            this.head.z -= 4.0F;
        } else {
            this.body.zRot = (float) (-Math.PI / 2);
            this.body.y += 5.0F;
            this.tail.xRot = (float) (-Math.PI * 5.0D / 6.0D);
            this.head.x += 2.0F;
            this.head.y += 2.99F;
        }
        this.head.yRot = (float) (-Math.PI * 2.0D / 3.0D);
        this.head.zRot = 0.0F;
    }

    private void setSittingPose(float ageScale) {
        this.head.xRot = 0.0F;
        this.head.yRot = 0.0F;
        if (this.baby) {
            this.body.xRot = -0.959931F;
            this.body.z = this.body.z - 4.5F * ageScale;
            this.body.y = this.body.y + 3.0F * ageScale;
            this.tail.y -= 0.6F;
            this.tail.z = this.tail.z - 2.0F * ageScale;
            this.tail.xRot = 0.95993114F;
            this.head.y -= 0.75F;
            this.rightFrontLeg.xRot = (float) (-Math.PI / 12);
            this.leftFrontLeg.xRot = (float) (-Math.PI / 12);
            this.rightFrontLeg.z -= 1.5F;
            this.leftFrontLeg.z -= 1.5F;
            this.rightFrontLeg.x += 0.01F;
            this.leftFrontLeg.x -= 0.01F;
            this.rightHindLeg.z -= 3.75F;
            this.leftHindLeg.z -= 3.75F;
            this.rightHindLeg.x += 0.01F;
            this.leftHindLeg.x -= 0.01F;
        } else {
            this.body.xRot = (float) (Math.PI / 6);
            this.body.y -= 7.0F;
            this.body.z += 3.0F;
            this.tail.xRot = (float) (Math.PI / 4);
            this.head.y -= 6.5F;
            this.head.z += 2.75F;
            this.rightFrontLeg.xRot = (float) (-Math.PI / 12);
            this.leftFrontLeg.xRot = (float) (-Math.PI / 12);
            this.rightHindLeg.xRot = (float) (-Math.PI * 5.0D / 12.0D);
            this.rightHindLeg.y += 4.0F;
            this.rightHindLeg.z -= 0.25F;
            this.leftHindLeg.xRot = (float) (-Math.PI * 5.0D / 12.0D);
            this.leftHindLeg.y += 4.0F;
            this.leftHindLeg.z -= 0.25F;
            this.tail.z--;
        }
    }

    /** AdultFoxModel.setPouncingPose (the baby's is FoxModel's, nothing). */
    private void setPouncingPose(float crouchAmount) {
        if (!this.baby) {
            float crouch = crouchAmount / 2.0F;
            this.body.y -= crouch;
            this.head.y -= crouch;
        }
    }
}
