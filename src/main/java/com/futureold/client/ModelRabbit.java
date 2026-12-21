package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;

import com.futureold.client.anim.BabyRabbitAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.client.anim.RabbitAnimation;
import com.futureold.entity.EntityRabbit;

/** Rabbit model, adult and baby, animated by 26.3 keyframes. */
public class ModelRabbit extends ModelBase {

    private final ModelPart root;
    private final ModelPart head;
    private final KeyframeAnimation hopAnimation;
    private final KeyframeAnimation idleHeadTiltAnimation;

    public ModelRabbit(boolean baby) {
        this.textureWidth = baby ? 32 : 64;
        this.textureHeight = baby ? 32 : 64;
        this.root = new ModelPart(this);
        if (baby) {
            createBabyLayer();
        } else {
            createAdultLayer();
        }
        this.head = this.root.getChild("body")
            .getChild("head");
        this.hopAnimation = (baby ? BabyRabbitAnimation.HOP : RabbitAnimation.HOP).bake(this.root);
        this.idleHeadTiltAnimation = (baby ? BabyRabbitAnimation.IDLE_HEAD_TILT : RabbitAnimation.IDLE_HEAD_TILT)
            .bake(this.root);
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** AdultRabbitModel.createBodyLayer. */
    private void createAdultLayer() {
        ModelPart body = this.root.child(
            "body",
            part().box(0, 0, -4.0F, -6.0F, -9.0F, 8, 6, 10)
                .pose(0.0F, 23.0F, 4.0F, -0.3927F, 0.0F, 0.0F));
        body.child(
            "tail",
            part().box(20, 16, -2.0F, -3.0084F, -1.0125F, 4, 4, 4)
                .pose(0.0F, -4.9916F, 0.0125F));
        ModelPart head = body.child(
            "head",
            part().box(0, 16, -2.5F, -3.0F, -4.0F, 5, 5, 5)
                .pose(0.0F, -5.2929F, -8.1213F, 0.3927F, 0.0F, 0.0F));
        head.child(
            "left_ear",
            part().box(32, 0, -1.0F, -4.2929F, -0.1213F, 2, 5, 1)
                .pose(1.5F, -3.7071F, -0.8787F));
        head.child(
            "right_ear",
            part().box(26, 0, -1.0F, -4.2929F, -0.1213F, 2, 5, 1)
                .pose(-1.5F, -3.7071F, -0.8787F));
        ModelPart frontLegs = body.child("frontlegs", part().pose(0.0F, -1.5349F, -6.3108F));
        frontLegs.child(
            "right_front_leg",
            part().box(36, 18, -0.9F, -1.0F, -0.9F, 2, 4, 2)
                .pose(-2.0F, 1.9239F, 0.3827F, 0.3927F, 0.0F, 0.0F));
        frontLegs.child(
            "left_front_leg",
            part().box(44, 18, -1.0F, -1.0F, -1.0F, 2, 4, 2)
                .pose(2.0F, 1.9239F, 0.4827F, 0.3927F, 0.0F, 0.0F));
        ModelPart backLegs = this.root.child("backlegs", part().pose(0.0F, 23.0F, 4.0F));
        ModelPart rightBackLeg = backLegs.child("right_hind_leg", part().pose(-3.0F, 0.5F, 0.0F));
        rightBackLeg.child(
            "right_haunch",
            part().box(20, 24, -1.0F, 0.0F, -5.0F, 2, 1, 6)
                .pose(0.0F, -0.5F, 0.0F, 0.0F, 0.3927F, 0.0F));
        ModelPart leftBackLeg = backLegs.child("left_hind_leg", part().pose(3.0F, 0.5F, 0.0F));
        leftBackLeg.child(
            "left_haunch",
            part().box(36, 24, -1.0F, 0.0F, -5.0F, 2, 1, 6)
                .pose(0.0F, -0.5F, 0.0F, 0.0F, -0.3927F, 0.0F));
    }

    /** BabyRabbitModel.createBodyLayer. */
    private void createBabyLayer() {
        ModelPart body = this.root.child("body", part().pose(0.0F, 23.0F, 1.6F));
        body.child(
            "body_r1",
            part().box(0, 8, -2.0F, -2.0F, -3.0F, 4, 3, 6)
                .pose(0.0F, -2.0F, -1.6F, -0.5236F, 0.0F, 0.0F));
        ModelPart tail = body.child("tail", part().pose(0.0F, -2.2F, 2.0F));
        tail.child(
            "tail_r1",
            part().box(0, 21, -1.4F, -2.0268F, -1.0177F, 3, 3, 3)
                .pose(-0.1F, 0.0F, 0.0F, -0.5236F, 0.0F, 0.0F));
        ModelPart head = body.child(
            "head",
            part().box(0, 0, -2.5F, -3.0F, -3.0F, 5, 4, 4)
                .pose(0.0F, -5.0F, -2.6F));
        head.child(
            "right_ear",
            part().box(18, 0, -1.0F, -3.5F, -0.5F, 2, 4, 1)
                .pose(-1.5F, -3.5F, -0.5F));
        head.child(
            "left_ear",
            part().box(24, 0, -1.0F, -3.5F, -0.5F, 2, 4, 1)
                .pose(1.5F, -3.5F, -0.5F));
        ModelPart frontLegs = body.child("frontlegs", part().pose(0.0F, -2.5F, -2.6F));
        ModelPart leftFrontLeg = frontLegs.child("left_front_leg", part().pose(1.0F, 1.0F, -0.5F, 0.3927F, 0.0F, 0.0F));
        leftFrontLeg.child(
            "left_front_leg_r1",
            part().box(18, 8, -0.5F, -1.5F, -0.5F, 1, 3, 1)
                .pose(0.0F, 1.0F, 0.0F, -0.3927F, 0.0F, 0.0F));
        ModelPart rightFrontLeg = frontLegs
            .child("right_front_leg", part().pose(-1.0F, 1.0F, -0.5F, 0.3927F, 0.0F, 0.0F));
        rightFrontLeg.child(
            "right_front_leg_r1",
            part().box(14, 8, -0.5F, -1.5F, -0.5F, 1, 3, 1)
                .pose(0.0F, 1.0F, 0.0F, -0.3927F, 0.0F, 0.0F));
        ModelPart backLegs = this.root.child("backlegs", part().pose(0.0F, 23.0F, 2.0F));
        ModelPart leftBackLeg = backLegs.child("left_hind_leg", part().pose(1.5F, 0.5F, 0.5F, 0.0F, 3.1416F, 0.0F));
        leftBackLeg.child(
            "left_haunch",
            part().box(10, 17, -2.0F, -0.5F, 0.0F, 2, 1, 3)
                .pose(1.0F, 0.0F, 0.5F, 0.0F, -0.7854F, 0.0F));
        ModelPart rightBackLeg = backLegs.child("right_hind_leg", part().pose(-1.5F, 0.5F, 0.5F, 0.0F, 3.1416F, 0.0F));
        rightBackLeg.child(
            "right_haunch",
            part().box(0, 17, -2.0F, -0.5F, 0.0F, 2, 1, 3)
                .pose(0.5F, 0.0F, -0.9F, 0.0F, 0.7854F, 0.0F));
    }

    /** RabbitModel.setupAnim, then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        EntityRabbit rabbit = (EntityRabbit) entity;
        this.root.resetPoseAll();
        if (!rabbit.idleHeadTiltAnimationState.isStarted()) {
            this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
            this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        }
        this.hopAnimation.apply(rabbit.hopAnimationState, ageInTicks);
        this.idleHeadTiltAnimation.apply(rabbit.idleHeadTiltAnimationState, ageInTicks);
        this.root.render(scale);
    }
}
