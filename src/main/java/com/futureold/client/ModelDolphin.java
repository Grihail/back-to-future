package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** Dolphin model, adult and baby: the body follows pitch and head turn, tail and fin beat while moving. */
public class ModelDolphin extends ModelBase {

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart tail;
    private final ModelPart tailFin;

    public ModelDolphin(boolean baby) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        float third = (float) (Math.PI / 3.0D);
        if (baby) {
            // BabyDolphinModel.createBodyLayer
            this.body = this.root.child(
                "body",
                part().box(20, 0, -3.0F, -2.5F, -4.0F, 6, 5, 8)
                    .pose(0.0F, 21.5F, 0.0F));
            ModelPart head = this.body.child(
                "head",
                part().box(0, 0, -3.0F, -3.5F, -4.0F, 6, 5, 4)
                    .pose(0.0F, 1.0F, -4.0F));
            head.child(
                "nose",
                part().box(0, 9, -1.0F, -1.0F, -2.0F, 2, 2, 2)
                    .pose(0.0F, 0.5F, -4.0F));
            this.body.child(
                "left_fin",
                part().box(34, 18, -0.5F, -1.5F, -0.5F, 1, 3, 6)
                    .pose(1.8F, 0.85F, -2.6F, 0.8727F, 0.0F, 1.7017F));
            this.body.child(
                "right_fin",
                part().boxMirrored(48, 18, -0.5F, -1.5F, -0.5F, 1, 3, 6)
                    .pose(-1.8F, 0.85F, -2.6F, 0.8727F, 0.0F, -1.7017F));
            this.tail = this.body.child(
                "tail",
                part().box(0, 13, -2.0F, -1.5F, 0.0F, 4, 3, 7)
                    .pose(0.0F, 1.0F, 4.0F));
            this.tailFin = this.tail.child(
                "tail_fin",
                part().box(22, 13, -4.0F, -0.5F, -1.0F, 8, 1, 4)
                    .pose(0.0F, 0.0F, 6.0F));
            this.body.child(
                "back_fin",
                part().box(42, 0, -0.5F, -1.0F, 1.0F, 1, 3, 4)
                    .pose(0.0F, -1.0F, -2.7F, 0.8727F, 0.0F, 0.0F));
        } else {
            // DolphinModel.createBodyLayer
            this.body = this.root.child(
                "body",
                part().box(22, 0, -4.0F, -7.0F, 0.0F, 8, 7, 13)
                    .pose(0.0F, 22.0F, -5.0F));
            this.body.child(
                "back_fin",
                part().box(51, 0, -0.5F, 0.0F, 8.0F, 1, 4, 5)
                    .pose(0.0F, 0.0F, 0.0F, third, 0.0F, 0.0F));
            this.body.child(
                "left_fin",
                part().boxMirrored(48, 20, -0.5F, -4.0F, 0.0F, 1, 4, 7)
                    .pose(2.0F, -2.0F, 4.0F, third, 0.0F, (float) (Math.PI * 2.0D / 3.0D)));
            this.body.child(
                "right_fin",
                part().box(48, 20, -0.5F, -4.0F, 0.0F, 1, 4, 7)
                    .pose(-2.0F, -2.0F, 4.0F, third, 0.0F, (float) (-Math.PI * 2.0D / 3.0D)));
            this.tail = this.body.child(
                "tail",
                part().box(0, 19, -2.0F, -2.5F, 0.0F, 4, 5, 11)
                    .pose(0.0F, -2.5F, 11.0F, -0.10471976F, 0.0F, 0.0F));
            this.tailFin = this.tail.child(
                "tail_fin",
                part().box(19, 20, -5.0F, -0.5F, 0.0F, 10, 1, 6)
                    .pose(0.0F, 0.0F, 9.0F));
            ModelPart head = this.body.child(
                "head",
                part().box(0, 0, -4.0F, -3.0F, -3.0F, 8, 7, 6)
                    .pose(0.0F, -4.0F, -3.0F));
            head.child(
                "nose",
                part().box(0, 13, -1.0F, 2.0F, -7.0F, 2, 2, 4)
                    .pose(0.0F, 0.0F, 0.0F));
        }
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        // setupAnim
        this.body.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.body.yRot = headYaw * (float) (Math.PI / 180.0D);
        // DolphinRenderer: isMoving, its horizontal movement
        double dx = entity.posX - entity.prevPosX;
        double dz = entity.posZ - entity.prevPosZ;
        if (dx * dx + dz * dz > 1.0E-7D) {
            this.body.xRot += -0.05F - 0.05F * MathHelper.cos(ageInTicks * 0.3F);
            this.tail.xRot = -0.1F * MathHelper.cos(ageInTicks * 0.3F);
            this.tailFin.xRot = -0.2F * MathHelper.cos(ageInTicks * 0.3F);
        }
        this.root.render(scale);
    }
}
