package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** 26.3 cow models: normal, warm, cold and calf. */
public class ModelCow26 extends ModelBase {

    public enum Kind {
        NORMAL,
        WARM,
        COLD,
        BABY
    }

    private final ModelPart root;
    final ModelPart head;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;

    public ModelCow26(Kind kind) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (kind == Kind.BABY) {
            createBabyLayer();
        } else {
            createBaseCowModel();
            if (kind == Kind.WARM) {
                createWarmHead();
            } else if (kind == Kind.COLD) {
                createColdParts();
            }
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

    /** CowModel.createBaseCowModel. */
    private void createBaseCowModel() {
        this.root.child(
            "head",
            part().box(0, 0, -4.0F, -4.0F, -6.0F, 8, 8, 6)
                .box(1, 33, -3.0F, 1.0F, -7.0F, 6, 3, 1)
                .box(22, 0, -5.0F, -5.0F, -5.0F, 1, 3, 1)
                .box(22, 0, 4.0F, -5.0F, -5.0F, 1, 3, 1)
                .pose(0.0F, 4.0F, -8.0F));
        this.root.child(
            "body",
            part().box(18, 4, -6.0F, -10.0F, -7.0F, 12, 18, 10)
                .box(52, 0, -2.0F, 2.0F, -8.0F, 4, 6, 1)
                .pose(0.0F, 5.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        // the left legs mirrored
        this.root.child(
            "right_hind_leg",
            part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
                .pose(-4.0F, 12.0F, 7.0F));
        this.root.child(
            "left_hind_leg",
            part().boxMirrored(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
                .pose(4.0F, 12.0F, 7.0F));
        this.root.child(
            "right_front_leg",
            part().box(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
                .pose(-4.0F, 12.0F, -5.0F));
        this.root.child(
            "left_front_leg",
            part().boxMirrored(0, 16, -2.0F, 0.0F, -2.0F, 4, 12, 4)
                .pose(4.0F, 12.0F, -5.0F));
    }

    /** WarmCowModel.createBodyLayer's head. */
    private void createWarmHead() {
        this.root.child(
            "head",
            part().box(0, 0, -4.0F, -4.0F, -6.0F, 8, 8, 6)
                .box(1, 33, -3.0F, 1.0F, -7.0F, 6, 3, 1)
                .box(27, 0, -8.0F, -3.0F, -5.0F, 4, 2, 2)
                .box(39, 0, -8.0F, -5.0F, -5.0F, 2, 2, 2)
                .boxMirrored(27, 0, 4.0F, -3.0F, -5.0F, 4, 2, 2)
                .boxMirrored(39, 0, 6.0F, -5.0F, -5.0F, 2, 2, 2)
                .pose(0.0F, 4.0F, -8.0F));
    }

    /** ColdCowModel.createBodyLayer's body (the coat first) and head (its horns children of it). */
    private void createColdParts() {
        this.root.child(
            "body",
            part().box(20, 32, -6.0F, -10.0F, -7.0F, 12, 18, 10, 0.5F)
                .box(18, 4, -6.0F, -10.0F, -7.0F, 12, 18, 10)
                .box(52, 0, -2.0F, 2.0F, -8.0F, 4, 6, 1)
                .pose(0.0F, 5.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        ModelPart head = part().box(0, 0, -4.0F, -4.0F, -6.0F, 8, 8, 6)
            .box(9, 33, -3.0F, 1.0F, -7.0F, 6, 3, 1)
            .pose(0.0F, 4.0F, -8.0F);
        head.child(
            "right_horn",
            part().box(0, 40, -1.5F, -4.5F, -0.5F, 2, 6, 2)
                .pose(-4.5F, -2.5F, -3.5F, 1.5708F, 0.0F, 0.0F));
        head.child(
            "left_horn",
            part().box(0, 32, -1.5F, -3.0F, -0.5F, 2, 6, 2)
                .pose(5.5F, -2.5F, -5.0F, 1.5708F, 0.0F, 0.0F));
        this.root.child("head", head);
    }

    /** BabyCowModel.createBodyLayer. */
    private void createBabyLayer() {
        this.root.child(
            "head",
            part().box(0, 18, -3.0F, -4.569F, -4.8333F, 6, 6, 5)
                .box(8, 29, 3.0F, -5.569F, -3.8333F, 1, 2, 1)
                .boxMirrored(4, 29, -4.0F, -5.569F, -3.8333F, 1, 2, 1)
                .box(12, 29, -2.0F, -1.569F, -5.8333F, 4, 3, 1)
                .pose(0.0F, 13.569F, -5.1667F));
        this.root.child(
            "body",
            part().box(0, 0, -7.0F, -7.0F, -1.0F, 8, 6, 12)
                .pose(3.0F, 19.0F, -5.0F));
        this.root.child(
            "right_front_leg",
            part().box(22, 18, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                .pose(-2.5F, 18.0F, -3.5F));
        this.root.child(
            "left_front_leg",
            part().box(34, 18, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                .pose(2.5F, 18.0F, -3.5F));
        this.root.child(
            "right_hind_leg",
            part().box(22, 27, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                .pose(-2.5F, 18.0F, 3.5F));
        this.root.child(
            "left_hind_leg",
            part().box(34, 27, -1.5F, 0.0F, -1.5F, 3, 6, 3)
                .pose(2.5F, 18.0F, 3.5F));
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
