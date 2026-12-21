package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityTurtle;

/** 26.3's turtle models, adult and baby: legs paddle on land and beat slowly in water. */
public class ModelTurtle extends ModelBase {

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart eggBelly;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;

    public ModelTurtle(boolean baby) {
        this.textureWidth = baby ? 16 : 128;
        this.textureHeight = baby ? 16 : 64;
        this.root = new ModelPart(this);
        if (baby) {
            // BabyTurtleModel.createBodyLayer
            this.root.child(
                "body",
                part().box(0, 0, -2.0F, -1.0F, -2.0F, 4, 2, 4)
                    .pose(0.0F, 22.9F, 1.0F));
            this.head = this.root.child(
                "head",
                part().box(0, 6, -1.5F, -2.0F, -3.0F, 3, 3, 3)
                    .pose(0.0F, 22.9F, -1.0F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().box(-1, 0, -2.0F, 0.0F, -0.5F, 2, 0, 1)
                    .pose(-2.0F, 23.9F, 2.5F));
            this.leftHindLeg = this.root.child(
                "left_hind_leg",
                part().box(-1, 1, 0.0F, 0.0F, -0.5F, 2, 0, 1)
                    .pose(2.0F, 23.9F, 2.5F));
            this.rightFrontLeg = this.root.child(
                "right_front_leg",
                part().box(8, 6, -2.0F, 0.0F, -0.5F, 2, 0, 1)
                    .pose(-2.0F, 23.9F, -0.5F));
            this.leftFrontLeg = this.root.child(
                "left_front_leg",
                part().box(8, 7, 0.0F, 0.0F, -0.5F, 2, 0, 1)
                    .pose(2.0F, 23.9F, -0.5F));
            this.eggBelly = null;
        } else {
            // AdultTurtleModel.createBodyLayer
            this.head = this.root.child(
                "head",
                part().box(3, 0, -3.0F, -1.0F, -3.0F, 6, 5, 6)
                    .pose(0.0F, 19.0F, -10.0F));
            this.root.child(
                "body",
                part().box(7, 37, -9.5F, 3.0F, -10.0F, 19, 20, 6)
                    .box(31, 1, -5.5F, 3.0F, -13.0F, 11, 18, 3)
                    .pose(0.0F, 11.0F, -10.0F, (float) (Math.PI / 2.0D), 0.0F, 0.0F));
            this.eggBelly = this.root.child(
                "egg_belly",
                part().box(70, 33, -4.5F, 3.0F, -14.0F, 9, 18, 1)
                    .pose(0.0F, 11.0F, -10.0F, (float) (Math.PI / 2.0D), 0.0F, 0.0F));
            this.rightHindLeg = this.root.child(
                "right_hind_leg",
                part().box(1, 23, -2.0F, 0.0F, 0.0F, 4, 1, 10)
                    .pose(-3.5F, 22.0F, 11.0F));
            this.leftHindLeg = this.root.child(
                "left_hind_leg",
                part().box(1, 12, -2.0F, 0.0F, 0.0F, 4, 1, 10)
                    .pose(3.5F, 22.0F, 11.0F));
            this.rightFrontLeg = this.root.child(
                "right_front_leg",
                part().box(27, 30, -13.0F, 0.0F, -2.0F, 13, 1, 5)
                    .pose(-5.0F, 21.0F, -4.0F));
            this.leftFrontLeg = this.root.child(
                "left_front_leg",
                part().box(27, 24, 0.0F, 0.0F, -2.0F, 13, 1, 5)
                    .pose(5.0F, 21.0F, -4.0F));
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        // QuadrupedModel.setupAnim
        float animationPos = limbSwing;
        float animationSpeed = limbSwingAmount;
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        this.rightHindLeg.xRot = MathHelper.cos(animationPos * 0.6662F) * 1.4F * animationSpeed;
        this.leftHindLeg.xRot = MathHelper.cos(animationPos * 0.6662F + (float) Math.PI) * 1.4F * animationSpeed;
        this.rightFrontLeg.xRot = MathHelper.cos(animationPos * 0.6662F + (float) Math.PI) * 1.4F * animationSpeed;
        this.leftFrontLeg.xRot = MathHelper.cos(animationPos * 0.6662F) * 1.4F * animationSpeed;
        // TurtleModel.setupAnim
        EntityTurtle turtle = entity instanceof EntityTurtle ? (EntityTurtle) entity : null;
        boolean onLand = turtle != null && turtle.isOnLand();
        boolean layingEgg = turtle != null && turtle.isLayingEgg();
        if (onLand) {
            float layEgg = layingEgg ? 4.0F : 1.0F;
            float layEggAmplitude = layingEgg ? 2.0F : 1.0F;
            float swingPos = animationPos * 5.0F;
            float frontSwing = MathHelper.cos(layEgg * swingPos);
            float hindSwing = MathHelper.cos(swingPos);
            this.rightFrontLeg.yRot = -frontSwing * 8.0F * animationSpeed * layEggAmplitude;
            this.leftFrontLeg.yRot = frontSwing * 8.0F * animationSpeed * layEggAmplitude;
            this.rightHindLeg.yRot = -hindSwing * 3.0F * animationSpeed;
            this.leftHindLeg.yRot = hindSwing * 3.0F * animationSpeed;
        } else {
            float swingScale = 0.5F * animationSpeed;
            float swing = MathHelper.cos(animationPos * 0.6662F * 0.6F) * swingScale;
            this.rightHindLeg.xRot = swing;
            this.leftHindLeg.xRot = -swing;
            this.rightFrontLeg.zRot = -swing;
            this.leftFrontLeg.zRot = swing;
        }
        // AdultTurtleModel.setupAnim: hasEgg is an adult's egg
        if (this.eggBelly != null) {
            this.eggBelly.visible = turtle != null && !turtle.isChild() && turtle.hasEgg();
            if (this.eggBelly.visible) {
                this.root.y--;
            }
        }
        this.root.render(scale);
    }
}
