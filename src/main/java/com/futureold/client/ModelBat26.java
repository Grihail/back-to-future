package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityBat;

import com.futureold.client.anim.BatAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.AnimationState;
import com.futureold.entity.BatAnimations;

/** 26.3's bat model; flying and hanging use 26.3's keyframe animations. */
public class ModelBat26 extends ModelBase {

    private final ModelPart root;
    private final ModelPart head;
    private final KeyframeAnimation flyingAnimation;
    private final KeyframeAnimation restingAnimation;

    public ModelBat26() {
        this.textureWidth = 32;
        this.textureHeight = 32;
        this.root = new ModelPart(this);
        ModelPart body = this.root.child(
            "body",
            part().box(0, 0, -1.5F, 0.0F, -1.0F, 3, 5, 2)
                .pose(0.0F, 17.0F, 0.0F));
        this.head = this.root.child(
            "head",
            part().box(0, 7, -2.0F, -3.0F, -1.0F, 4, 3, 2)
                .pose(0.0F, 17.0F, 0.0F));
        this.head.child(
            "right_ear",
            part().box(1, 15, -2.5F, -4.0F, 0.0F, 3, 5, 0)
                .pose(-1.5F, -2.0F, 0.0F));
        this.head.child(
            "left_ear",
            part().box(8, 15, -0.1F, -3.0F, 0.0F, 3, 5, 0)
                .pose(1.1F, -3.0F, 0.0F));
        ModelPart rightWing = body.child(
            "right_wing",
            part().box(12, 0, -2.0F, -2.0F, 0.0F, 2, 7, 0)
                .pose(-1.5F, 0.0F, 0.0F));
        rightWing.child(
            "right_wing_tip",
            part().box(16, 0, -6.0F, -2.0F, 0.0F, 6, 8, 0)
                .pose(-2.0F, 0.0F, 0.0F));
        ModelPart leftWing = body.child(
            "left_wing",
            part().box(12, 7, 0.0F, -2.0F, 0.0F, 2, 7, 0)
                .pose(1.5F, 0.0F, 0.0F));
        leftWing.child(
            "left_wing_tip",
            part().box(16, 8, 0.0F, -2.0F, 0.0F, 6, 8, 0)
                .pose(2.0F, 0.0F, 0.0F));
        body.child(
            "feet",
            part().box(16, 16, -1.5F, 0.0F, 0.0F, 3, 2, 0)
                .pose(0.0F, 5.0F, 0.0F));
        this.flyingAnimation = BatAnimation.BAT_FLYING.bake(this.root);
        this.restingAnimation = BatAnimation.BAT_RESTING.bake(this.root);
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** BatModel.setupAnim, then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        EntityBat bat = (EntityBat) entity;
        BatAnimations states = BatAnimations.of(bat);
        AnimationState fly = states.futureold$flyAnimationState();
        AnimationState rest = states.futureold$restAnimationState();
        if (!fly.isStarted() && !rest.isStarted()) {
            // Not ticked on a client yet (NEI's preview): as setupAnimationStates would start it
            (bat.getIsBatHanging() ? rest : fly).start(bat.ticksExisted);
        }
        this.root.resetPoseAll();
        if (bat.getIsBatHanging()) {
            this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        }
        this.flyingAnimation.apply(fly, ageInTicks);
        this.restingAnimation.apply(rest, ageInTicks);
        this.root.render(scale);
    }
}
