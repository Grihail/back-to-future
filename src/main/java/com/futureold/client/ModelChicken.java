package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.client.anim.ModelPart;

/** Chicken models (adult, cold, baby): legs swing and wings flap. */
public class ModelChicken extends ModelBase {

    public enum Kind {
        NORMAL,
        COLD,
        BABY
    }

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart rightWing;
    private final ModelPart leftWing;

    public ModelChicken(Kind kind) {
        this.textureWidth = kind == Kind.BABY ? 16 : 64;
        this.textureHeight = kind == Kind.BABY ? 16 : 32;
        this.root = new ModelPart(this);
        if (kind == Kind.BABY) {
            createBabyLayer();
        } else {
            createAdultLayer(kind == Kind.COLD);
        }
        this.head = kind == Kind.BABY ? null : this.root.getChild("head");
        this.rightLeg = this.root.getChild("right_leg");
        this.leftLeg = this.root.getChild("left_leg");
        this.rightWing = this.root.getChild("right_wing");
        this.leftWing = this.root.getChild("left_wing");
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** AdultChickenModel.createBaseChickenModel, with ColdChickenModel's body and head in place of the cold's. */
    private void createAdultLayer(boolean cold) {
        ModelPart head = this.root.child(
            "head",
            cold ? part().box(0, 0, -2.0F, -6.0F, -2.0F, 4, 6, 3)
                .box(44, 0, -3.0F, -7.0F, -2.015F, 6, 3, 4)
                .pose(0.0F, 15.0F, -4.0F)
                : part().box(0, 0, -2.0F, -6.0F, -2.0F, 4, 6, 3)
                    .pose(0.0F, 15.0F, -4.0F));
        head.child("beak", part().box(14, 0, -2.0F, -4.0F, -4.0F, 4, 2, 2));
        head.child("red_thing", part().box(14, 4, -1.0F, -2.0F, -3.0F, 2, 2, 2));
        ModelPart body = part().box(0, 9, -3.0F, -4.0F, -3.0F, 6, 8, 6);
        if (cold) {
            body.box(38, 9, 0.0F, 3.0F, -1.0F, 0, 3, 5);
        }
        this.root.child("body", body.pose(0.0F, 16.0F, 0.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        this.root.child(
            "right_leg",
            part().box(26, 0, -1.0F, 0.0F, -3.0F, 3, 5, 3)
                .pose(-2.0F, 19.0F, 1.0F));
        this.root.child(
            "left_leg",
            part().box(26, 0, -1.0F, 0.0F, -3.0F, 3, 5, 3)
                .pose(1.0F, 19.0F, 1.0F));
        this.root.child(
            "right_wing",
            part().box(24, 13, 0.0F, 0.0F, -3.0F, 1, 4, 6)
                .pose(-4.0F, 13.0F, 0.0F));
        this.root.child(
            "left_wing",
            part().box(24, 13, -1.0F, 0.0F, -3.0F, 1, 4, 6)
                .pose(4.0F, 13.0F, 0.0F));
    }

    /** BabyChickenModel.createBodyLayer. */
    private void createBabyLayer() {
        this.root.child(
            "body",
            part().box(0, 0, -2.0F, -2.25F, -0.75F, 4, 4, 4)
                .box(10, 8, -1.0F, -0.25F, -1.75F, 2, 1, 1)
                .pose(0.0F, 20.25F, -1.25F));
        this.root.child(
            "left_leg",
            part().box(2, 2, -0.5F, 0.0F, 0.0F, 1, 2, 0)
                .box(0, 1, -0.5F, 2.0F, -1.0F, 1, 0, 1)
                .pose(1.0F, 22.0F, 0.5F));
        this.root.child(
            "right_leg",
            part().box(0, 2, -0.5F, 0.0F, 0.0F, 1, 2, 0)
                .box(0, 0, -0.5F, 2.0F, -1.0F, 1, 0, 1)
                .pose(-1.0F, 22.0F, 0.5F));
        this.root.child(
            "right_wing",
            part().box(6, 8, 0.0F, 0.0F, -1.0F, 1, 0, 2)
                .pose(2.0F, 20.0F, 0.0F));
        this.root.child(
            "left_wing",
            part().box(4, 8, -1.0F, 0.0F, -1.0F, 1, 0, 2)
                .pose(-2.0F, 20.0F, 0.0F));
    }

    /** ChickenModel.setupAnim (and AdultChickenModel's head following the look), then the parts. */
    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float flap, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        if (this.head != null) {
            this.head.xRot = headPitch * (float) (Math.PI / 180.0D);
            this.head.yRot = headYaw * (float) (Math.PI / 180.0D);
        }
        this.rightLeg.xRot = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        this.leftLeg.xRot = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.rightWing.zRot = flap;
        this.leftWing.zRot = -flap;
        this.root.render(scale);
    }
}
