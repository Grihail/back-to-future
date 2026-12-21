package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** Strider model, adult and baby, with swinging legs and flowing bristles. */
public class ModelStrider extends ModelBase {

    private final boolean baby;
    private final ModelPart root;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart body;
    private final ModelPart[] bristles;

    public ModelStrider(boolean baby) {
        this.baby = baby;
        this.root = new ModelPart(this);
        if (baby) {
            // BabyStriderModel.createBodyLayer
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.body = this.root.child(
                "body",
                part().box(0, 0, -3.5F, -3.75F, -4.0F, 7, 7, 8)
                    .pose(0.0F, 16.75F, 0.0F));
            this.rightLeg = this.root.child(
                "right_leg",
                part().box(0, 24, -1.0F, 0.0F, -1.0F, 2, 4, 2)
                    .pose(-1.5F, 20.0F, 0.0F));
            this.leftLeg = this.root.child(
                "left_leg",
                part().box(8, 24, -1.0F, 0.0F, -1.0F, 2, 4, 2)
                    .pose(1.5F, 20.0F, 0.0F));
            ModelPart back = this.body.child(
                "bristle0",
                part().box(0, 21, -3.5F, -2.5F, 0.0F, 7, 3, 0)
                    .pose(0.0F, -4.25F, 2.0F));
            ModelPart middle = this.body.child(
                "bristle1",
                part().box(0, 18, -3.5F, -2.5F, 0.0F, 7, 3, 0)
                    .pose(0.0F, -4.25F, 0.0F));
            ModelPart front = this.body.child(
                "bristle2",
                part().box(0, 15, -3.5F, -2.5F, 0.0F, 7, 3, 0)
                    .pose(0.0F, -4.25F, -2.0F));
            // front, middle, back (animateBristle's first, second, third)
            this.bristles = new ModelPart[] { front, middle, back };
        } else {
            // AdultStriderModel.createBodyLayer
            this.textureWidth = 64;
            this.textureHeight = 128;
            this.rightLeg = this.root.child(
                "right_leg",
                part().box(0, 32, -2.0F, 0.0F, -2.0F, 4, 16, 4)
                    .pose(-4.0F, 8.0F, 0.0F));
            this.leftLeg = this.root.child(
                "left_leg",
                part().box(0, 55, -2.0F, 0.0F, -2.0F, 4, 16, 4)
                    .pose(4.0F, 8.0F, 0.0F));
            this.body = this.root.child(
                "body",
                part().box(0, 0, -8.0F, -6.0F, -8.0F, 16, 14, 16)
                    .pose(0.0F, 1.0F, 0.0F));
            ModelPart rightBottom = this.body.child(
                "right_bottom_bristle",
                part().boxMirrored(16, 65, -12.0F, 0.0F, 0.0F, 12, 0, 16)
                    .pose(-8.0F, 4.0F, -8.0F, 0.0F, 0.0F, -1.2217305F));
            ModelPart rightMiddle = this.body.child(
                "right_middle_bristle",
                part().boxMirrored(16, 49, -12.0F, 0.0F, 0.0F, 12, 0, 16)
                    .pose(-8.0F, -1.0F, -8.0F, 0.0F, 0.0F, -1.134464F));
            ModelPart rightTop = this.body.child(
                "right_top_bristle",
                part().boxMirrored(16, 33, -12.0F, 0.0F, 0.0F, 12, 0, 16)
                    .pose(-8.0F, -5.0F, -8.0F, 0.0F, 0.0F, -0.87266463F));
            ModelPart leftTop = this.body.child(
                "left_top_bristle",
                part().box(16, 33, 0.0F, 0.0F, 0.0F, 12, 0, 16)
                    .pose(8.0F, -6.0F, -8.0F, 0.0F, 0.0F, 0.87266463F));
            ModelPart leftMiddle = this.body.child(
                "left_middle_bristle",
                part().box(16, 49, 0.0F, 0.0F, 0.0F, 12, 0, 16)
                    .pose(8.0F, -2.0F, -8.0F, 0.0F, 0.0F, 1.134464F));
            ModelPart leftBottom = this.body.child(
                "left_bottom_bristle",
                part().box(16, 65, 0.0F, 0.0F, 0.0F, 12, 0, 16)
                    .pose(8.0F, 3.0F, -8.0F, 0.0F, 0.0F, 1.2217305F));
            this.bristles = new ModelPart[] { rightTop, rightMiddle, rightBottom, leftTop, leftMiddle, leftBottom };
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** setupAnim (StriderModel's, then the adult's or the baby's customAnimations). */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        float animationPos = limbSwing;
        float animationSpeed = Math.min(limbSwingAmount, 0.25F);
        if (entity.riddenByEntity == null) {
            this.body.xRot = headPitch * (float) (Math.PI / 180.0D);
            this.body.yRot = headYaw * (float) (Math.PI / 180.0D);
        } else {
            this.body.xRot = 0.0F;
            this.body.yRot = 0.0F;
        }
        float speed = 1.5F;
        this.body.zRot = 0.1F * MathHelper.sin(animationPos * speed) * 4.0F * animationSpeed;
        this.leftLeg.xRot = MathHelper.sin(animationPos * speed * 0.5F) * 2.0F * animationSpeed;
        this.rightLeg.xRot = MathHelper.sin(animationPos * speed * 0.5F + (float) Math.PI) * 2.0F * animationSpeed;
        this.leftLeg.zRot = (float) (Math.PI / 18.0D) * MathHelper.cos(animationPos * speed * 0.5F) * animationSpeed;
        this.rightLeg.zRot = (float) (Math.PI / 18.0D) * MathHelper.cos(animationPos * speed * 0.5F + (float) Math.PI)
            * animationSpeed;
        float bristleFlow = MathHelper.cos(animationPos * speed + (float) Math.PI) * animationSpeed;
        if (this.baby) {
            this.body.y = 17.25F - 1.0F * MathHelper.cos(animationPos * speed) * 2.0F * animationSpeed;
            this.leftLeg.y = 20.0F + 2.0F * MathHelper.sin(animationPos * speed * 0.5F + (float) Math.PI) * 2.0F
                * animationSpeed;
            this.rightLeg.y = 20.0F + 2.0F * MathHelper.sin(animationPos * speed * 0.5F) * 2.0F * animationSpeed;
            animateBristle(ageInTicks, bristleFlow, 0, true);
        } else {
            // the bristles' rest, set again each frame
            this.bristles[2].zRot = -1.2217305F;
            this.bristles[1].zRot = -1.134464F;
            this.bristles[0].zRot = -0.87266463F;
            this.bristles[3].zRot = 0.87266463F;
            this.bristles[4].zRot = 1.134464F;
            this.bristles[5].zRot = 1.2217305F;
            animateBristle(ageInTicks, bristleFlow, 0, false);
            animateBristle(ageInTicks, bristleFlow, 3, false);
            this.body.y = 2.0F - 2.0F * MathHelper.cos(animationPos * speed) * 2.0F * animationSpeed;
            this.leftLeg.y = 8.0F + 2.0F * MathHelper.sin(animationPos * speed * 0.5F + (float) Math.PI) * 2.0F
                * animationSpeed;
            this.rightLeg.y = 8.0F + 2.0F * MathHelper.sin(animationPos * speed * 0.5F) * 2.0F * animationSpeed;
        }
        this.root.render(scale);
    }

    /** Turns three bristles by the walk and waves them with age. */
    private void animateBristle(float ageInTicks, float bristleFlow, int from, boolean xAxis) {
        float[] add = {
            bristleFlow * 0.6F + 0.1F * MathHelper.sin(ageInTicks * 0.4F),
            bristleFlow * 1.2F + 0.1F * MathHelper.sin(ageInTicks * 0.2F),
            bristleFlow * 1.3F + 0.05F * MathHelper.sin(ageInTicks * -0.4F) };
        for (int i = 0; i < 3; i++) {
            ModelPart p = this.bristles[from + i];
            if (xAxis) {
                p.xRot += add[i];
            } else {
                p.zRot += add[i];
            }
        }
    }
}
