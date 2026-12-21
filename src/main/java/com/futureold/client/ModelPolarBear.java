package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import com.futureold.client.anim.ModelPart;
import com.futureold.entity.EntityPolarBear;

/** Polar bear models, adult and baby: quadruped walk, and standing up on its hind legs. */
public class ModelPolarBear extends ModelBase {

    private static final float ADULT_SCALE = 1.2F;

    private final boolean baby;
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    /** The frame's partial tick, set by the renderer. */
    float partialTicks;

    public ModelPolarBear(boolean baby) {
        this.baby = baby;
        this.textureWidth = baby ? 64 : 128;
        this.textureHeight = 64;
        this.root = new ModelPart(this);
        if (baby) {
            createBabyLayer();
        } else {
            createAdultLayer();
        }
        this.head = this.root.getChild("head");
        this.body = this.root.getChild("body");
        this.rightHindLeg = this.root.getChild("right_hind_leg");
        this.leftHindLeg = this.root.getChild("left_hind_leg");
        this.rightFrontLeg = this.root.getChild("right_front_leg");
        this.leftFrontLeg = this.root.getChild("left_front_leg");
    }

    private ModelPart part() {
        return new ModelPart(this);
    }

    /** PolarBearModel.createBodyLayer (before its scaling). */
    private void createAdultLayer() {
        this.root.child(
            "head",
            part().box(0, 0, -3.5F, -3.0F, -3.0F, 7, 7, 7)
                .box(0, 44, -2.5F, 1.0F, -6.0F, 5, 3, 3)
                .box(26, 0, -4.5F, -4.0F, -1.0F, 2, 2, 1)
                .boxMirrored(26, 0, 2.5F, -4.0F, -1.0F, 2, 2, 1)
                .pose(0.0F, 10.0F, -16.0F));
        this.root.child(
            "body",
            part().box(0, 19, -5.0F, -13.0F, -7.0F, 14, 14, 11)
                .box(39, 0, -4.0F, -25.0F, -7.0F, 12, 12, 10)
                .pose(-2.0F, 9.0F, 12.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        this.root.child(
            "right_hind_leg",
            part().box(50, 22, -2.0F, 0.0F, -2.0F, 4, 10, 8)
                .pose(-4.5F, 14.0F, 6.0F));
        this.root.child(
            "left_hind_leg",
            part().box(50, 22, -2.0F, 0.0F, -2.0F, 4, 10, 8)
                .pose(4.5F, 14.0F, 6.0F));
        this.root.child(
            "right_front_leg",
            part().box(50, 40, -2.0F, 0.0F, -2.0F, 4, 10, 6)
                .pose(-3.5F, 14.0F, -8.0F));
        this.root.child(
            "left_front_leg",
            part().box(50, 40, -2.0F, 0.0F, -2.0F, 4, 10, 6)
                .pose(3.5F, 14.0F, -8.0F));
    }

    /** BabyPolarBearModel.createBodyLayer. */
    private void createBabyLayer() {
        this.root.child(
            "body",
            part().box(0, 9, -4.0F, -3.5F, -6.0F, 8, 7, 12)
                .pose(0.0F, 17.5F, 0.0F));
        this.root.child(
            "head",
            part().box(0, 0, -3.0F, -2.625F, -4.25F, 6, 5, 4)
                .box(20, 3, -2.0F, 0.375F, -6.25F, 4, 2, 2)
                .box(20, 0, -4.0F, -3.625F, -2.75F, 2, 2, 1)
                .box(26, 0, 2.0F, -3.625F, -2.75F, 2, 2, 1)
                .pose(0.0F, 18.625F, -5.75F));
        this.root.child(
            "right_hind_leg",
            part().box(0, 34, -1.5F, -0.5F, -1.5F, 3, 3, 3)
                .pose(-2.5F, 21.5F, 4.5F));
        this.root.child(
            "left_hind_leg",
            part().box(12, 34, -1.5F, -0.5F, -1.5F, 3, 3, 3)
                .pose(2.5F, 21.5F, 4.5F));
        this.root.child(
            "right_front_leg",
            part().box(0, 28, -1.5F, -0.5F, -1.5F, 3, 3, 3)
                .pose(-2.5F, 21.5F, -4.5F));
        this.root.child(
            "left_front_leg",
            part().box(12, 28, -1.5F, -0.5F, -1.5F, 3, 3, 3)
                .pose(2.5F, 21.5F, -4.5F));
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        this.root.resetPoseAll();
        setupAnim((EntityPolarBear) entity, limbSwing, limbSwingAmount, headYaw, headPitch);
        if (this.baby) {
            this.root.render(scale);
        } else {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, 24.016F * (1.0F - ADULT_SCALE) * scale, 0.0F);
            GL11.glScalef(ADULT_SCALE, ADULT_SCALE, ADULT_SCALE);
            this.root.render(scale);
            GL11.glPopMatrix();
        }
    }

    /** QuadrupedModel.setupAnim, then PolarBearModel's stand. */
    private void setupAnim(EntityPolarBear bear, float walkPos, float walkSpeed, float yRot, float xRot) {
        this.head.xRot = xRot * (float) (Math.PI / 180.0D);
        this.head.yRot = yRot * (float) (Math.PI / 180.0D);
        this.rightHindLeg.xRot = MathHelper.cos(walkPos * 0.6662F) * 1.4F * walkSpeed;
        this.leftHindLeg.xRot = MathHelper.cos(walkPos * 0.6662F + (float) Math.PI) * 1.4F * walkSpeed;
        this.rightFrontLeg.xRot = MathHelper.cos(walkPos * 0.6662F + (float) Math.PI) * 1.4F * walkSpeed;
        this.leftFrontLeg.xRot = MathHelper.cos(walkPos * 0.6662F) * 1.4F * walkSpeed;
        float stand = bear.getStandingAnimationScale(this.partialTicks);
        float standScale = stand * stand;
        float bodyAgeScale = bear.isChild() ? 0.5F : 1.0F;
        this.body.xRot -= standScale * (float) Math.PI * 0.35F;
        this.body.y += standScale * bodyAgeScale * 2.0F;
        this.rightFrontLeg.y -= standScale * bodyAgeScale * 20.0F;
        this.rightFrontLeg.z += standScale * bodyAgeScale * 4.0F;
        this.rightFrontLeg.xRot -= standScale * (float) Math.PI * 0.45F;
        this.leftFrontLeg.y = this.rightFrontLeg.y;
        this.leftFrontLeg.z = this.rightFrontLeg.z;
        this.leftFrontLeg.xRot -= standScale * (float) Math.PI * 0.45F;
        this.head.y -= standScale * 24.0F;
        this.head.z += standScale * 13.0F;
        this.head.xRot += standScale * (float) Math.PI * 0.15F;
    }
}
