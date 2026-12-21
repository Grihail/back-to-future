package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** 26.3's sheep, wool and lamb models; the head lowers while eating grass. */
public class ModelSheep26 extends ModelBase {

    public enum Kind {
        ADULT,
        WOOL,
        BABY
    }

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    /** Sheep.getHeadEatPositionScale and getHeadEatAngleScale (NaN: not eating, the look's pitch). */
    private float headEatPositionScale;
    private float headEatAngleScale = Float.NaN;

    public ModelSheep26(Kind kind) {
        this.textureWidth = 64;
        this.textureHeight = 32;
        this.root = new ModelPart(this);
        if (kind == Kind.BABY) {
            createBabyLayer();
        } else if (kind == Kind.WOOL) {
            createFurLayer();
        } else {
            createBodyLayer();
        }
        this.head = this.root.getChild("head");
        this.rightHindLeg = this.root.getChild("right_hind_leg");
        this.leftHindLeg = this.root.getChild("left_hind_leg");
        this.rightFrontLeg = this.root.getChild("right_front_leg");
        this.leftFrontLeg = this.root.getChild("left_front_leg");
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** SheepModel.createBodyLayer. */
    private void createBodyLayer() {
        this.root.child(
            "head",
            part().box(0, 0, -3.0F, -4.0F, -6.0F, 6, 6, 8)
                .pose(0.0F, 6.0F, -8.0F));
        this.root.child(
            "body",
            part().box(28, 8, -4.0F, -10.0F, -7.0F, 8, 16, 6)
                .pose(0.0F, 5.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        // QuadrupedModel.createLegs(12): the right legs mirrored, the left ones plain
        this.root.child("right_hind_leg", part().boxMirrored(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
            .pose(-3.0F, 12.0F, 7.0F));
        this.root.child("left_hind_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
            .pose(3.0F, 12.0F, 7.0F));
        this.root.child("right_front_leg", part().boxMirrored(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
            .pose(-3.0F, 12.0F, -5.0F));
        this.root.child("left_front_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
            .pose(3.0F, 12.0F, -5.0F));
    }

    /** SheepFurModel.createFurLayer. */
    private void createFurLayer() {
        this.root.child(
            "head",
            part().box(0, 0, -3.0F, -4.0F, -4.0F, 6, 6, 6, 0.6F)
                .pose(0.0F, 6.0F, -8.0F));
        this.root.child(
            "body",
            part().box(28, 8, -4.0F, -10.0F, -7.0F, 8, 16, 6, 1.75F)
                .pose(0.0F, 5.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        this.root.child("right_hind_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, 0.5F)
            .pose(-3.0F, 12.0F, 7.0F));
        this.root.child("left_hind_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, 0.5F)
            .pose(3.0F, 12.0F, 7.0F));
        this.root.child("right_front_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, 0.5F)
            .pose(-3.0F, 12.0F, -5.0F));
        this.root.child("left_front_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, 0.5F)
            .pose(3.0F, 12.0F, -5.0F));
    }

    /** BabySheepModel.createBodyLayer. */
    private void createBabyLayer() {
        this.root.child(
            "body",
            part().box(0, 10, -3.0F, -2.0F, -4.5F, 6, 4, 9)
                .pose(0.0F, 17.0F, 0.5F));
        this.root.child(
            "head",
            part().box(0, 0, -2.5F, -4.5F, -3.5F, 5, 5, 5)
                .pose(0.0F, 15.5F, -2.5F));
        this.root.child("right_hind_leg", part().box(0, 23, -1.0F, 0.0F, -1.0F, 2, 5, 2)
            .pose(-2.0F, 19.0F, 3.0F));
        this.root.child("left_hind_leg", part().box(24, 12, -1.0F, 0.0F, -1.0F, 2, 5, 2)
            .pose(2.0F, 19.0F, 3.0F));
        this.root.child("right_front_leg", part().box(8, 23, -1.0F, 0.0F, -1.0F, 2, 5, 2)
            .pose(-2.0F, 19.0F, -2.0F));
        this.root.child("left_front_leg", part().box(24, 5, -1.0F, 0.0F, -1.0F, 2, 5, 2)
            .pose(2.0F, 19.0F, -2.0F));
    }

    /** SheepRenderer.extractRenderState: the eating head's scales at this frame. */
    @Override
    public void setLivingAnimations(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partial) {
        this.headEatPositionScale = 0.0F;
        this.headEatAngleScale = Float.NaN;
        if (entity instanceof EntitySheep) {
            EntitySheep sheep = (EntitySheep) entity;
            this.headEatPositionScale = sheep.func_70894_j(partial);
            // no eating timer left: getHeadEatAngleScale is the look's pitch, which render is given
            if (this.headEatPositionScale > 0.0F) {
                this.headEatAngleScale = sheep.func_70890_k(partial);
            }
        }
    }

    /** SheepModel.setupAnim (QuadrupedModel's, then the eating head), then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
        this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        this.rightHindLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        this.leftHindLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.rightFrontLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.leftFrontLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        float ageScale = entity instanceof EntityLivingBase && ((EntityLivingBase) entity).isChild() ? 0.5F : 1.0F;
        this.head.y += this.headEatPositionScale * 9.0F * ageScale;
        if (!Float.isNaN(this.headEatAngleScale)) {
            this.head.xRot = this.headEatAngleScale;
        }
        this.root.render(scale);
    }
}
