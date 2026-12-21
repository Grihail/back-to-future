package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;

import com.futureold.client.anim.BreezeAnimation;
import com.futureold.client.anim.KeyframeAnimation;
import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityBreeze;

/** Breeze model: one mesh in three layers (body, wind, eyes) animated by keyframes. */
final class ModelBreeze extends ModelBase {

    enum Layer {
        BODY,
        WIND,
        EYES
    }

    private final ModelPart mesh;
    private final KeyframeAnimation idleAnimation, shootAnimation, slideAnimation, slideBackAnimation, inhaleAnimation,
        jumpAnimation;

    ModelBreeze(Layer layer) {
        boolean wind = layer == Layer.WIND;
        this.textureWidth = wind ? 128 : 32;
        this.textureHeight = wind ? 128 : 32;
        boolean body = layer == Layer.BODY;
        boolean eyes = layer != Layer.WIND;
        this.mesh = new ModelPart(this);
        ModelPart bodyPart = this.mesh.child("body", new ModelPart(this).pose(0.0F, 0.0F, 0.0F));
        ModelPart rods = bodyPart.child("rods", new ModelPart(this).pose(0.0F, 8.0F, 0.0F));
        ModelPart rod1 = rods.child(
            "rod_1",
            new ModelPart(this).pose(2.5981F, -3.0F, 1.5F, -2.7489F, -1.0472F, 3.1416F));
        ModelPart rod2 = rods.child(
            "rod_2",
            new ModelPart(this).pose(-2.5981F, -3.0F, 1.5F, -2.7489F, 1.0472F, 3.1416F));
        ModelPart rod3 = rods.child("rod_3", new ModelPart(this).pose(0.0F, -3.0F, -3.0F, 0.3927F, 0.0F, 0.0F));
        ModelPart head = bodyPart.child("head", new ModelPart(this).pose(0.0F, 4.0F, 0.0F));
        ModelPart eyesPart = head.child("eyes", new ModelPart(this).pose(0.0F, 0.0F, 0.0F));
        if (body) {
            rod1.box(0, 17, -1.0F, 0.0F, -3.0F, 2, 8, 2);
            rod2.box(0, 17, -1.0F, 0.0F, -3.0F, 2, 8, 2);
            rod3.box(0, 17, -1.0F, 0.0F, -3.0F, 2, 8, 2);
            head.box(4, 24, -5.0F, -5.0F, -4.2F, 10, 3, 4)
                .box(0, 0, -4.0F, -8.0F, -4.0F, 8, 8, 8);
        }
        if (eyes) {
            eyesPart.box(4, 24, -5.0F, -5.0F, -4.2F, 10, 3, 4)
                .box(0, 0, -4.0F, -8.0F, -4.0F, 8, 8, 8);
        }
        ModelPart windBody = this.mesh.child("wind_body", new ModelPart(this).pose(0.0F, 0.0F, 0.0F));
        ModelPart windBottom = windBody.child("wind_bottom", new ModelPart(this).pose(0.0F, 24.0F, 0.0F));
        ModelPart windMid = windBottom.child("wind_mid", new ModelPart(this).pose(0.0F, -7.0F, 0.0F));
        ModelPart windTop = windMid.child("wind_top", new ModelPart(this).pose(0.0F, -6.0F, 0.0F));
        if (wind) {
            windBottom.box(1, 83, -2.5F, -7.0F, -2.5F, 5, 7, 5);
            windMid.box(74, 28, -6.0F, -6.0F, -6.0F, 12, 6, 12)
                .box(78, 32, -4.0F, -6.0F, -4.0F, 8, 6, 8)
                .box(49, 71, -2.5F, -6.0F, -2.5F, 5, 6, 5);
            windTop.box(0, 0, -9.0F, -8.0F, -9.0F, 18, 8, 18)
                .box(6, 6, -6.0F, -8.0F, -6.0F, 12, 8, 12)
                .box(105, 57, -2.5F, -8.0F, -2.5F, 5, 8, 5);
        }
        this.idleAnimation = BreezeAnimation.IDLE.bake(this.mesh);
        this.shootAnimation = BreezeAnimation.SHOOT.bake(this.mesh);
        this.slideAnimation = BreezeAnimation.SLIDE.bake(this.mesh);
        this.slideBackAnimation = BreezeAnimation.SLIDE_BACK.bake(this.mesh);
        this.inhaleAnimation = BreezeAnimation.INHALE.bake(this.mesh);
        this.jumpAnimation = BreezeAnimation.JUMP.bake(this.mesh);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        EntityBreeze breeze = (EntityBreeze) entity;
        this.mesh.resetPoseAll();
        this.idleAnimation.apply(breeze.idle, ageInTicks);
        this.shootAnimation.apply(breeze.shoot, ageInTicks);
        this.slideAnimation.apply(breeze.slide, ageInTicks);
        this.slideBackAnimation.apply(breeze.slideBack, ageInTicks);
        this.inhaleAnimation.apply(breeze.inhale, ageInTicks);
        this.jumpAnimation.apply(breeze.longJump, ageInTicks);
        this.mesh.render(scale);
    }
}
