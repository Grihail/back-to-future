package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import com.futureold.client.anim.ModelPart;

/** 26.3's fish models (CodModel, SalmonModel, TropicalFishSmall/LargeModel, Pufferfish*Model), 32x32. */
final class ModelFish {

    private ModelFish() {}

    private static final float PI_4 = (float) (Math.PI / 4);

    /** CodModel: its tail fin wags (half again as much out of water). */
    static final class Cod extends ModelBase {

        private final ModelPart root;
        private final ModelPart tailFin;

        Cod() {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.root = new ModelPart(this);
            this.root.child("body", new ModelPart(this).box(0, 0, -1.0F, -2.0F, 0.0F, 2, 4, 7).pose(0.0F, 22.0F, 0.0F));
            this.root.child("head", new ModelPart(this).box(11, 0, -1.0F, -2.0F, -3.0F, 2, 4, 3).pose(0.0F, 22.0F, 0.0F));
            this.root.child("nose", new ModelPart(this).box(0, 0, -1.0F, -2.0F, -1.0F, 2, 3, 1).pose(0.0F, 22.0F, -3.0F));
            this.root.child(
                "right_fin",
                new ModelPart(this).box(22, 1, -2.0F, 0.0F, -1.0F, 2, 0, 2)
                    .pose(-1.0F, 23.0F, 0.0F, 0.0F, 0.0F, -PI_4));
            this.root.child(
                "left_fin",
                new ModelPart(this).box(22, 4, 0.0F, 0.0F, -1.0F, 2, 0, 2)
                    .pose(1.0F, 23.0F, 0.0F, 0.0F, 0.0F, PI_4));
            this.tailFin = this.root
                .child("tail_fin", new ModelPart(this).box(22, 3, 0.0F, -2.0F, 0.0F, 0, 4, 4).pose(0.0F, 22.0F, 7.0F));
            this.root
                .child("top_fin", new ModelPart(this).box(20, -6, 0.0F, -1.0F, -1.0F, 0, 1, 6).pose(0.0F, 20.0F, 0.0F));
        }

        @Override
        public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
            float headPitch, float scale) {
            this.root.resetPoseAll();
            float amplitude = entity.isInWater() ? 1.0F : 1.5F;
            this.tailFin.yRot = -amplitude * 0.45F * MathHelper.sin(0.6F * ageInTicks);
            this.root.render(scale);
        }
    }

    /** Salmon model at a size; its back half wags, more out of water. */
    static final class Salmon extends ModelBase {

        private final ModelPart root;
        private final ModelPart bodyBack;
        private final float factor;

        Salmon(float factor) {
            this.factor = factor;
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.root = new ModelPart(this);
            ModelPart bodyFront = this.root.child(
                "body_front",
                new ModelPart(this).box(0, 0, -1.5F, -2.5F, 0.0F, 3, 5, 8)
                    .pose(0.0F, 20.0F, -7.2F));
            this.bodyBack = this.root.child(
                "body_back",
                new ModelPart(this).box(0, 13, -1.5F, -2.5F, 0.0F, 3, 5, 8)
                    .pose(0.0F, 20.0F, 0.8000002F));
            this.root.child("head", new ModelPart(this).box(22, 0, -1.0F, -2.0F, -3.0F, 2, 4, 3).pose(0.0F, 20.0F, -7.2F));
            this.bodyBack
                .child("back_fin", new ModelPart(this).box(20, 10, 0.0F, -2.5F, 0.0F, 0, 5, 6).pose(0.0F, 0.0F, 8.0F));
            bodyFront.child(
                "top_front_fin",
                new ModelPart(this).box(2, 1, 0.0F, 0.0F, 0.0F, 0, 2, 3)
                    .pose(0.0F, -4.5F, 5.0F));
            this.bodyBack.child(
                "top_back_fin",
                new ModelPart(this).box(0, 2, 0.0F, 0.0F, 0.0F, 0, 2, 4)
                    .pose(0.0F, -4.5F, -1.0F));
            this.root.child(
                "right_fin",
                new ModelPart(this).box(-4, 0, -2.0F, 0.0F, 0.0F, 2, 0, 2)
                    .pose(-1.5F, 21.5F, -7.2F, 0.0F, 0.0F, -PI_4));
            this.root.child(
                "left_fin",
                new ModelPart(this).box(0, 0, 0.0F, 0.0F, 0.0F, 2, 0, 2)
                    .pose(1.5F, 21.5F, -7.2F, 0.0F, 0.0F, PI_4));
        }

        @Override
        public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
            float headPitch, float scale) {
            this.root.resetPoseAll();
            float amplitude = 1.0F;
            float angle = 1.0F;
            if (!entity.isInWater()) {
                amplitude = 1.3F;
                angle = 1.7F;
            }
            this.bodyBack.yRot = -amplitude * 0.25F * MathHelper.sin(angle * 0.6F * ageInTicks);
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, 24.016F * (1.0F - this.factor) * scale, 0.0F);
            GL11.glScalef(this.factor, this.factor, this.factor);
            this.root.render(scale);
            GL11.glPopMatrix();
        }
    }

    /** TropicalFishSmallModel / TropicalFishLargeModel (the pattern's grown by 0.008): its tail wags. */
    static final class Tropical extends ModelBase {

        private final ModelPart root;
        private final ModelPart tail;

        Tropical(boolean large, float g) {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.root = new ModelPart(this);
            if (large) {
                this.root.child(
                    "body",
                    new ModelPart(this).box(0, 20, -1.0F, -3.0F, -3.0F, 2, 6, 6, g)
                        .pose(0.0F, 19.0F, 0.0F));
                this.tail = this.root.child(
                    "tail",
                    new ModelPart(this).box(21, 16, 0.0F, -3.0F, 0.0F, 0, 6, 5, g)
                        .pose(0.0F, 19.0F, 3.0F));
                this.root.child(
                    "right_fin",
                    new ModelPart(this).box(2, 16, -2.0F, 0.0F, 0.0F, 2, 2, 0, g)
                        .pose(-1.0F, 20.0F, 0.0F, 0.0F, PI_4, 0.0F));
                this.root.child(
                    "left_fin",
                    new ModelPart(this).box(2, 12, 0.0F, 0.0F, 0.0F, 2, 2, 0, g)
                        .pose(1.0F, 20.0F, 0.0F, 0.0F, -PI_4, 0.0F));
                this.root.child(
                    "top_fin",
                    new ModelPart(this).box(20, 11, 0.0F, -4.0F, 0.0F, 0, 4, 6, g)
                        .pose(0.0F, 16.0F, -3.0F));
                this.root.child(
                    "bottom_fin",
                    new ModelPart(this).box(20, 21, 0.0F, 0.0F, 0.0F, 0, 4, 6, g)
                        .pose(0.0F, 22.0F, -3.0F));
            } else {
                this.root.child(
                    "body",
                    new ModelPart(this).box(0, 0, -1.0F, -1.5F, -3.0F, 2, 3, 6, g)
                        .pose(0.0F, 22.0F, 0.0F));
                this.tail = this.root.child(
                    "tail",
                    new ModelPart(this).box(22, -6, 0.0F, -1.5F, 0.0F, 0, 3, 6, g)
                        .pose(0.0F, 22.0F, 3.0F));
                this.root.child(
                    "right_fin",
                    new ModelPart(this).box(2, 16, -2.0F, -1.0F, 0.0F, 2, 2, 0, g)
                        .pose(-1.0F, 22.5F, 0.0F, 0.0F, PI_4, 0.0F));
                this.root.child(
                    "left_fin",
                    new ModelPart(this).box(2, 12, 0.0F, -1.0F, 0.0F, 2, 2, 0, g)
                        .pose(1.0F, 22.5F, 0.0F, 0.0F, -PI_4, 0.0F));
                this.root.child(
                    "top_fin",
                    new ModelPart(this).box(10, -5, 0.0F, -3.0F, 0.0F, 0, 3, 6, g)
                        .pose(0.0F, 20.5F, -3.0F));
            }
        }

        @Override
        public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
            float headPitch, float scale) {
            this.root.resetPoseAll();
            float amplitude = entity.isInWater() ? 1.0F : 1.5F;
            this.tail.yRot = -amplitude * 0.45F * MathHelper.sin(0.6F * ageInTicks);
            this.root.render(scale);
        }
    }

    /** PufferfishSmallModel / MidModel / BigModel (puff state 0, 1, 2): its side fins flap. */
    static final class Puffer extends ModelBase {

        private final ModelPart root;
        private final ModelPart leftFin;
        private final ModelPart rightFin;

        Puffer(int state) {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.root = new ModelPart(this);
            ModelPart r = this.root;
            if (state == 0) {
                r.child("body", new ModelPart(this).box(0, 27, -1.5F, -2.0F, -1.5F, 3, 2, 3).pose(0.0F, 23.0F, 0.0F));
                r.child("right_eye", new ModelPart(this).box(24, 6, -1.5F, 0.0F, -1.5F, 1, 1, 1).pose(0.0F, 20.0F, 0.0F));
                r.child("left_eye", new ModelPart(this).box(28, 6, 0.5F, 0.0F, -1.5F, 1, 1, 1).pose(0.0F, 20.0F, 0.0F));
                r.child("back_fin", new ModelPart(this).box(-3, 0, -1.5F, 0.0F, 0.0F, 3, 0, 3).pose(0.0F, 22.0F, 1.5F));
                this.rightFin = r.child(
                    "right_fin",
                    new ModelPart(this).box(25, 0, -1.0F, 0.0F, 0.0F, 1, 0, 2)
                        .pose(-1.5F, 22.0F, -1.5F));
                this.leftFin = r.child(
                    "left_fin",
                    new ModelPart(this).box(25, 0, 0.0F, 0.0F, 0.0F, 1, 0, 2)
                        .pose(1.5F, 22.0F, -1.5F));
            } else if (state == 1) {
                r.child("body", new ModelPart(this).box(12, 22, -2.5F, -5.0F, -2.5F, 5, 5, 5).pose(0.0F, 22.0F, 0.0F));
                this.rightFin = r.child(
                    "right_blue_fin",
                    new ModelPart(this).box(24, 0, -2.0F, 0.0F, 0.0F, 2, 0, 2)
                        .pose(-2.5F, 18.0F, -1.5F));
                this.leftFin = r.child(
                    "left_blue_fin",
                    new ModelPart(this).box(24, 3, 0.0F, 0.0F, 0.0F, 2, 0, 2)
                        .pose(2.5F, 18.0F, -1.5F));
                r.child(
                    "top_front_fin",
                    new ModelPart(this).box(19, 17, -2.5F, -1.0F, 0.0F, 5, 1, 0)
                        .pose(0.0F, 17.0F, -2.5F, PI_4, 0.0F, 0.0F));
                r.child(
                    "top_back_fin",
                    new ModelPart(this).box(11, 17, -2.5F, -1.0F, 0.0F, 5, 1, 0)
                        .pose(0.0F, 17.0F, 2.5F, -PI_4, 0.0F, 0.0F));
                r.child(
                    "right_front_fin",
                    new ModelPart(this).box(5, 17, -1.0F, -5.0F, 0.0F, 1, 5, 0)
                        .pose(-2.5F, 22.0F, -2.5F, 0.0F, -PI_4, 0.0F));
                r.child(
                    "right_back_fin",
                    new ModelPart(this).box(9, 17, -1.0F, -5.0F, 0.0F, 1, 5, 0)
                        .pose(-2.5F, 22.0F, 2.5F, 0.0F, PI_4, 0.0F));
                r.child(
                    "left_back_fin",
                    new ModelPart(this).box(1, 17, 0.0F, -5.0F, 0.0F, 1, 5, 0)
                        .pose(2.5F, 22.0F, 2.5F, 0.0F, -PI_4, 0.0F));
                r.child(
                    "left_front_fin",
                    new ModelPart(this).box(1, 17, 0.0F, -5.0F, 0.0F, 1, 5, 0)
                        .pose(2.5F, 22.0F, -2.5F, 0.0F, PI_4, 0.0F));
                r.child(
                    "bottom_back_fin",
                    new ModelPart(this).box(18, 20, 0.0F, 0.0F, 0.0F, 5, 1, 0)
                        .pose(-2.5F, 22.0F, 2.5F, PI_4, 0.0F, 0.0F));
                r.child(
                    "bottom_front_fin",
                    new ModelPart(this).box(17, 19, -2.5F, 0.0F, 0.0F, 5, 1, 1)
                        .pose(0.0F, 22.0F, -2.5F, -PI_4, 0.0F, 0.0F));
            } else {
                r.child("body", new ModelPart(this).box(0, 0, -4.0F, -8.0F, -4.0F, 8, 8, 8).pose(0.0F, 22.0F, 0.0F));
                this.rightFin = r.child(
                    "right_blue_fin",
                    new ModelPart(this).box(24, 0, -2.0F, 0.0F, -1.0F, 2, 1, 2)
                        .pose(-4.0F, 15.0F, -2.0F));
                this.leftFin = r.child(
                    "left_blue_fin",
                    new ModelPart(this).box(24, 3, 0.0F, 0.0F, -1.0F, 2, 1, 2)
                        .pose(4.0F, 15.0F, -2.0F));
                r.child(
                    "top_front_fin",
                    new ModelPart(this).box(15, 17, -4.0F, -1.0F, 0.0F, 8, 1, 0)
                        .pose(0.0F, 14.0F, -4.0F, PI_4, 0.0F, 0.0F));
                r.child(
                    "top_middle_fin",
                    new ModelPart(this).box(14, 16, -4.0F, -1.0F, 0.0F, 8, 1, 1)
                        .pose(0.0F, 14.0F, 0.0F));
                r.child(
                    "top_back_fin",
                    new ModelPart(this).box(23, 18, -4.0F, -1.0F, 0.0F, 8, 1, 0)
                        .pose(0.0F, 14.0F, 4.0F, -PI_4, 0.0F, 0.0F));
                r.child(
                    "right_front_fin",
                    new ModelPart(this).box(5, 17, -1.0F, -8.0F, 0.0F, 1, 8, 0)
                        .pose(-4.0F, 22.0F, -4.0F, 0.0F, -PI_4, 0.0F));
                r.child(
                    "left_front_fin",
                    new ModelPart(this).box(1, 17, 0.0F, -8.0F, 0.0F, 1, 8, 0)
                        .pose(4.0F, 22.0F, -4.0F, 0.0F, PI_4, 0.0F));
                r.child(
                    "bottom_front_fin",
                    new ModelPart(this).box(15, 20, -4.0F, 0.0F, 0.0F, 8, 1, 0)
                        .pose(0.0F, 22.0F, -4.0F, -PI_4, 0.0F, 0.0F));
                r.child(
                    "bottom_middle_fin",
                    new ModelPart(this).box(15, 20, -4.0F, 0.0F, 0.0F, 8, 1, 0)
                        .pose(0.0F, 22.0F, 0.0F));
                r.child(
                    "bottom_back_fin",
                    new ModelPart(this).box(15, 20, -4.0F, 0.0F, 0.0F, 8, 1, 0)
                        .pose(0.0F, 22.0F, 4.0F, PI_4, 0.0F, 0.0F));
                r.child(
                    "right_back_fin",
                    new ModelPart(this).box(9, 17, -1.0F, -8.0F, 0.0F, 1, 8, 0)
                        .pose(-4.0F, 22.0F, 4.0F, 0.0F, PI_4, 0.0F));
                r.child(
                    "left_back_fin",
                    new ModelPart(this).box(9, 17, 0.0F, -8.0F, 0.0F, 1, 8, 0)
                        .pose(4.0F, 22.0F, 4.0F, 0.0F, -PI_4, 0.0F));
            }
        }

        @Override
        public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
            float headPitch, float scale) {
            this.root.resetPoseAll();
            this.rightFin.zRot = -0.2F + 0.4F * MathHelper.sin(ageInTicks * 0.2F);
            this.leftFin.zRot = 0.2F - 0.4F * MathHelper.sin(ageInTicks * 0.2F);
            this.root.render(scale);
        }
    }
}
