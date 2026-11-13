package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;

import com.futureold.client.anim.AnimationDefinition;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.client.anim.SnifferAnimation;
import com.futureold.entity.EntitySniffer;

/**
 * 26.3's SnifferModel, of the adult's layer (SnifferModel.createBodyLayer, 192 by 192) or the snifflet's
 * (SniffletModel.createBodyLayer, 128 by 128): the head turns with the look, the walk animation plays (the searching
 * one while it searches; its speed at most 9, scaled 100; a baby's walk 3 times as far, by 1.7.10's renderer), then
 * the dig, long sniff, stand up, happy and sniff sniff animations by their states.
 * <p>
 * 26.3's renderer draws the snifflet's layer with SnifferModel, not SniffletModel: its BABY_TRANSFORM (a larger head)
 * is never applied, nor here.
 */
public class ModelSniffer extends ModelBase {

    private static final float WALK_ANIMATION_SPEED_MAX = 9.0F;
    private static final float WALK_ANIMATION_SCALE_FACTOR = 100.0F;

    private final ModelPart root;
    private final ModelPart head;
    private final KeyframeAnimation sniffSearchAnimation;
    private final KeyframeAnimation walkAnimation;
    private final KeyframeAnimation digAnimation;
    private final KeyframeAnimation longSniffAnimation;
    private final KeyframeAnimation standUpAnimation;
    private final KeyframeAnimation happyAnimation;
    private final KeyframeAnimation sniffSniffAnimation;

    public ModelSniffer(boolean baby) {
        this.root = baby ? babyLayer() : adultLayer();
        this.head = this.root.getChild("bone")
            .getChild("body")
            .getChild("head");
        this.sniffSearchAnimation = bake(SnifferAnimation.SNIFFER_SNIFF_SEARCH);
        this.walkAnimation = bake(SnifferAnimation.SNIFFER_WALK);
        this.digAnimation = bake(SnifferAnimation.SNIFFER_DIG);
        this.longSniffAnimation = bake(SnifferAnimation.SNIFFER_LONGSNIFF);
        this.standUpAnimation = bake(SnifferAnimation.SNIFFER_STAND_UP);
        this.happyAnimation = bake(SnifferAnimation.SNIFFER_HAPPY);
        this.sniffSniffAnimation = bake(SnifferAnimation.SNIFFER_SNIFFSNIFF);
    }

    private KeyframeAnimation bake(AnimationDefinition definition) {
        return definition.bake(this.root);
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** SnifferModel.createBodyLayer. */
    private ModelPart adultLayer() {
        this.textureWidth = 192;
        this.textureHeight = 192;
        ModelPart root = part();
        ModelPart bone = root.child("bone", part().pose(0.0F, 5.0F, 0.0F));
        ModelPart body = bone.child(
            "body",
            part().box(62, 68, -12.5F, -14.0F, -20.0F, 25, 29, 40)
                .box(62, 0, -12.5F, -14.0F, -20.0F, 25, 24, 40, 0.5F)
                .box(87, 68, -12.5F, 12.0F, -20.0F, 25, 0, 40)
                .pose(0.0F, 0.0F, 0.0F));
        bone.child("right_front_leg", part().box(32, 87, -3.5F, -1.0F, -4.0F, 7, 10, 8).pose(-7.5F, 10.0F, -15.0F));
        bone.child("right_mid_leg", part().box(32, 105, -3.5F, -1.0F, -4.0F, 7, 10, 8).pose(-7.5F, 10.0F, 0.0F));
        bone.child("right_hind_leg", part().box(32, 123, -3.5F, -1.0F, -4.0F, 7, 10, 8).pose(-7.5F, 10.0F, 15.0F));
        bone.child("left_front_leg", part().box(0, 87, -3.5F, -1.0F, -4.0F, 7, 10, 8).pose(7.5F, 10.0F, -15.0F));
        bone.child("left_mid_leg", part().box(0, 105, -3.5F, -1.0F, -4.0F, 7, 10, 8).pose(7.5F, 10.0F, 0.0F));
        bone.child("left_hind_leg", part().box(0, 123, -3.5F, -1.0F, -4.0F, 7, 10, 8).pose(7.5F, 10.0F, 15.0F));
        ModelPart head = body.child(
            "head",
            part().box(8, 15, -6.5F, -7.5F, -11.5F, 13, 18, 11)
                .box(8, 4, -6.5F, 7.5F, -11.5F, 13, 0, 11)
                .pose(0.0F, 6.5F, -19.48F));
        head.child("left_ear", part().box(2, 0, 0.0F, 0.0F, -3.0F, 1, 19, 7).pose(6.51F, -7.5F, -4.51F));
        head.child("right_ear", part().box(48, 0, -1.0F, 0.0F, -3.0F, 1, 19, 7).pose(-6.51F, -7.5F, -4.51F));
        head.child("nose", part().box(10, 45, -6.5F, -2.0F, -9.0F, 13, 2, 9).pose(0.0F, -4.5F, -11.5F));
        head.child("lower_beak", part().box(10, 57, -6.5F, -7.0F, -8.0F, 13, 12, 9).pose(0.0F, 2.5F, -12.5F));
        return root;
    }

    /** SniffletModel.createBodyLayer. */
    private ModelPart babyLayer() {
        this.textureWidth = 128;
        this.textureHeight = 128;
        ModelPart root = part();
        ModelPart bone = root.child("bone", part().pose(0.0F, 24.0F, 0.0F));
        ModelPart body = bone.child(
            "body",
            part().box(0, 35, -13.0F, -14.0F, -0.5F, 14, 14, 20, 0.25F)
                .box(0, 0, -13.0F, -14.0F, -0.5F, 14, 15, 20)
                .box(68, 0, -13.0F, 0.0F, -0.5F, 14, 0, 20)
                .pose(6.0F, -3.0F, -9.5F));
        ModelPart head = body.child(
            "head",
            part().box(68, 20, -5.0F, -4.25F, -7.5F, 10, 9, 9)
                .box(88, 20, -5.0F, 3.75F, -7.5F, 10, 0, 9)
                .pose(-6.0F, -4.75F, 0.0F));
        head.child("left_ear", part().box(104, 38, 0.0F, 0.0F, -2.0F, 1, 11, 3).pose(5.0F, -4.25F, -1.5F));
        head.child("right_ear", part().box(96, 38, -1.0F, 0.0F, -2.0F, 1, 11, 3).pose(-5.0F, -4.25F, -1.5F));
        head.child("nose", part().box(68, 47, -5.0F, -3.0F, -2.0F, 10, 3, 4).pose(0.0F, -1.25F, -9.5F));
        head.child("lower_beak", part().box(68, 38, -5.0F, -2.5F, -2.0F, 10, 5, 4).pose(0.0F, 1.25F, -9.5F));
        bone.child("right_front_leg", part().box(0, 69, -2.0F, -1.0F, -2.0F, 4, 5, 4).pose(-4.0F, -4.0F, -7.0F));
        bone.child("right_mid_leg", part().box(0, 78, -2.0F, -1.0F, -2.0F, 4, 5, 4).pose(-4.0F, -4.0F, 0.0F));
        bone.child("right_hind_leg", part().box(0, 87, -2.0F, -1.0F, -2.0F, 4, 5, 4).pose(-4.0F, -4.0F, 7.0F));
        bone.child("left_front_leg", part().box(16, 69, -2.0F, -1.0F, -2.0F, 4, 5, 4).pose(4.0F, -4.0F, -7.0F));
        bone.child("left_mid_leg", part().box(16, 78, -2.0F, -1.0F, -2.0F, 4, 5, 4).pose(4.0F, -4.0F, 0.0F));
        bone.child("left_hind_leg", part().box(16, 87, -2.0F, -1.0F, -2.0F, 4, 5, 4).pose(4.0F, -4.0F, 7.0F));
        return root;
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        if (entity instanceof EntitySniffer) {
            EntitySniffer sniffer = (EntitySniffer) entity;
            if (sniffer.isSearching()) {
                this.sniffSearchAnimation
                    .applyWalk(limbSwing, limbSwingAmount, WALK_ANIMATION_SPEED_MAX, WALK_ANIMATION_SCALE_FACTOR);
            } else {
                this.walkAnimation
                    .applyWalk(limbSwing, limbSwingAmount, WALK_ANIMATION_SPEED_MAX, WALK_ANIMATION_SCALE_FACTOR);
            }
            this.digAnimation.apply(sniffer.diggingAnimationState, ageInTicks);
            this.longSniffAnimation.apply(sniffer.sniffingAnimationState, ageInTicks);
            this.standUpAnimation.apply(sniffer.risingAnimationState, ageInTicks);
            this.happyAnimation.apply(sniffer.feelingHappyAnimationState, ageInTicks);
            this.sniffSniffAnimation.apply(sniffer.scentingAnimationState, ageInTicks);
        }
        this.root.render(scale);
    }
}
