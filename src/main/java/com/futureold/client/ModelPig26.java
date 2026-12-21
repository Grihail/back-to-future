package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** Pig models on 64x64 textures: regular, cold with a coat, and the piglet's own. */
public class ModelPig26 extends ModelBase {

    public enum Kind {
        NORMAL,
        COLD,
        BABY,
        SADDLE
    }

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;

    public ModelPig26(Kind kind) {
        this.textureWidth = kind == Kind.BABY ? 32 : 64;
        this.textureHeight = kind == Kind.BABY ? 32 : 64;
        this.root = new ModelPart(this);
        if (kind == Kind.BABY) {
            createBabyLayer();
        } else {
            createAdultLayer(kind == Kind.SADDLE ? 0.5F : 0.0F, kind == Kind.COLD);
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

    /** PigModel.createBasePigModel (QuadrupedModel.createBodyMesh(6, true, false, g)), ColdPigModel's body. */
    private void createAdultLayer(float g, boolean cold) {
        this.root.child(
            "head",
            part().box(0, 0, -4.0F, -4.0F, -8.0F, 8, 8, 8, g)
                .box(16, 16, -2.0F, 0.0F, -9.0F, 4, 3, 1, g)
                .pose(0.0F, 12.0F, -6.0F));
        ModelPart body = cold ? part().box(28, 8, -5.0F, -10.0F, -7.0F, 10, 16, 8)
            .box(28, 32, -5.0F, -10.0F, -7.0F, 10, 16, 8, 0.5F) : part().box(28, 8, -5.0F, -10.0F, -7.0F, 10, 16, 8, g);
        this.root.child("body", body.pose(0.0F, 11.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        // createLegs: the right legs plain, the left ones mirrored
        this.root.child("right_hind_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, g)
            .pose(-3.0F, 18.0F, 7.0F));
        this.root.child("left_hind_leg", part().boxMirrored(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, g)
            .pose(3.0F, 18.0F, 7.0F));
        this.root.child("right_front_leg", part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, g)
            .pose(-3.0F, 18.0F, -5.0F));
        this.root.child("left_front_leg", part().boxMirrored(0, 16, -2.0F, 0.0F, -2.0F, 4, 6, 4, g)
            .pose(3.0F, 18.0F, -5.0F));
    }

    /** BabyPigModel.createBodyLayer. */
    private void createBabyLayer() {
        this.root.child(
            "body",
            part().box(0, 0, -3.5F, -3.0F, -4.5F, 7, 6, 9)
                .pose(0.0F, 19.0F, 0.5F));
        this.root.child(
            "head",
            part().box(0, 15, -3.5F, -5.0F, -5.0F, 7, 6, 6, 0.025F)
                .box(6, 27, -1.5F, -1.975F, -6.0F, 3, 2, 1, 0.015F)
                .pose(0.0F, 19.0F, -2.0F));
        this.root.child("left_front_leg", part().box(0, 0, -1.0F, 0.0F, -1.0F, 2, 2, 2)
            .pose(2.5F, 22.0F, -3.0F));
        this.root.child("right_front_leg", part().box(23, 0, -1.0F, 0.0F, -1.0F, 2, 2, 2)
            .pose(-2.5F, 22.0F, -3.0F));
        this.root.child("left_hind_leg", part().box(0, 4, -1.0F, 0.0F, -1.0F, 2, 2, 2)
            .pose(2.5F, 22.0F, 4.0F));
        this.root.child("right_hind_leg", part().box(23, 4, -1.0F, 0.0F, -1.0F, 2, 2, 2)
            .pose(-2.5F, 22.0F, 4.0F));
    }

    /** QuadrupedModel.setupAnim, then the parts. */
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
        this.root.render(scale);
    }
}
