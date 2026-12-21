package com.futureold.client;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.futureold.entity.EntityModIllager;
import com.futureold.entity.EntityModMonster;
import com.futureold.item.Crossbows;
import com.futureold.item.ItemCrossbow;

/** Illager model on ModelBiped, with 26.3's arm poses; the renderer sets its state. */
public class ModelIllager extends ModelBiped {

    private static final float PI = (float) Math.PI;

    private final ModelRenderer head;
    private final ModelRenderer body;
    private final ModelRenderer arms;
    private final ModelRenderer rightLeg;
    private final ModelRenderer leftLeg;
    private final ModelRenderer rightArm;
    private final ModelRenderer leftArm;

    // the render state (IllagerRenderState)
    private EntityModIllager.ArmPose armPose = EntityModIllager.ArmPose.NEUTRAL;
    private boolean riding;
    private boolean mainHandEmpty = true;
    private float maxCrossbowChargeDuration;
    private float ticksUsingItem;

    public ModelIllager() {
        super(0.0F, 0.0F, 64, 64);
        this.head = part(0, 0);
        this.head.addBox(-4.0F, -10.0F, -4.0F, 8, 10, 8);
        this.head.setRotationPoint(0.0F, 0.0F, 0.0F);
        ModelRenderer nose = part(24, 0);
        nose.addBox(-1.0F, -1.0F, -6.0F, 2, 4, 2);
        nose.setRotationPoint(0.0F, -2.0F, 0.0F);
        this.head.addChild(nose);
        // the hat (32, 0; 8 x 12 x 8 grown 0.45) is hidden on the pillager
        this.body = part(16, 20);
        this.body.addBox(-4.0F, 0.0F, -3.0F, 8, 12, 6);
        this.body.setTextureOffset(0, 38)
            .addBox(-4.0F, 0.0F, -3.0F, 8, 20, 6, 0.5F);
        this.body.setRotationPoint(0.0F, 0.0F, 0.0F);
        this.arms = part(44, 22);
        this.arms.addBox(-8.0F, -2.0F, -2.0F, 4, 8, 4);
        this.arms.setTextureOffset(40, 38)
            .addBox(-4.0F, 2.0F, -2.0F, 8, 4, 4);
        this.arms.setRotationPoint(0.0F, 3.0F, -1.0F);
        this.arms.rotateAngleX = -0.75F;
        ModelRenderer leftShoulder = part(44, 22);
        leftShoulder.mirror = true;
        leftShoulder.addBox(4.0F, -2.0F, -2.0F, 4, 8, 4);
        this.arms.addChild(leftShoulder);
        this.rightLeg = part(0, 22);
        this.rightLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4);
        this.rightLeg.setRotationPoint(-2.0F, 12.0F, 0.0F);
        this.leftLeg = part(0, 22);
        this.leftLeg.mirror = true;
        this.leftLeg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4);
        this.leftLeg.setRotationPoint(2.0F, 12.0F, 0.0F);
        this.rightArm = part(40, 46);
        this.rightArm.addBox(-3.0F, -2.0F, -2.0F, 4, 12, 4);
        this.rightArm.setRotationPoint(-5.0F, 2.0F, 0.0F);
        this.leftArm = part(40, 46);
        this.leftArm.mirror = true;
        this.leftArm.addBox(-1.0F, -2.0F, -2.0F, 4, 12, 4);
        this.leftArm.setRotationPoint(5.0F, 2.0F, 0.0F);
        // ModelBiped's parts the renderer's items follow
        this.bipedHead = this.head;
        this.bipedBody = this.body;
        this.bipedRightArm = this.rightArm;
        this.bipedLeftArm = this.leftArm;
        this.bipedRightLeg = this.rightLeg;
        this.bipedLeftLeg = this.leftLeg;
    }

    private ModelRenderer part(int u, int v) {
        ModelRenderer r = new ModelRenderer(this, u, v);
        r.setTextureSize(64, 64);
        return r;
    }

    /** The state of an illager for this draw (IllagerRenderer.extractRenderState). */
    public void setState(EntityModIllager e, float partial) {
        ItemStack held = e.getHeldItem();
        this.riding = e.ridingEntity != null;
        this.mainHandEmpty = held == null;
        this.armPose = e.getArmPose();
        this.maxCrossbowChargeDuration = this.armPose == EntityModIllager.ArmPose.CROSSBOW_CHARGE && held != null
            && held.getItem() instanceof ItemCrossbow ? Crossbows.chargeDuration(held) : 0.0F;
        this.ticksUsingItem = ((EntityModMonster) e).isUsingItem() ? e.clientUseTicks + partial : 0.0F;
    }

    @Override
    public void render(Entity e, float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale) {
        setRotationAngles(limbSwing, limbAmount, age, headYaw, headPitch, scale, e);
        this.head.render(scale);
        this.body.render(scale);
        this.rightLeg.render(scale);
        this.leftLeg.render(scale);
        if (this.arms.showModel) {
            this.arms.render(scale);
        }
        if (this.rightArm.showModel) {
            this.rightArm.render(scale);
        }
        if (this.leftArm.showModel) {
            this.leftArm.render(scale);
        }
    }

    /** IllagerModel.setupAnim (from the pose of the layer, EntityModel.resetPose). */
    @Override
    public void setRotationAngles(float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale, Entity e) {
        resetArm(this.rightArm, -5.0F);
        resetArm(this.leftArm, 5.0F);
        this.head.rotateAngleY = headYaw * PI / 180.0F;
        this.head.rotateAngleX = headPitch * PI / 180.0F;
        if (this.riding) {
            this.rightArm.rotateAngleX = -PI / 5.0F;
            this.rightArm.rotateAngleY = 0.0F;
            this.rightArm.rotateAngleZ = 0.0F;
            this.leftArm.rotateAngleX = -PI / 5.0F;
            this.leftArm.rotateAngleY = 0.0F;
            this.leftArm.rotateAngleZ = 0.0F;
            this.rightLeg.rotateAngleX = -1.4137167F;
            this.rightLeg.rotateAngleY = PI / 10.0F;
            this.rightLeg.rotateAngleZ = 0.07853982F;
            this.leftLeg.rotateAngleX = -1.4137167F;
            this.leftLeg.rotateAngleY = -PI / 10.0F;
            this.leftLeg.rotateAngleZ = -0.07853982F;
        } else {
            this.rightArm.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F + PI) * 2.0F * limbAmount * 0.5F;
            this.rightArm.rotateAngleY = 0.0F;
            this.rightArm.rotateAngleZ = 0.0F;
            this.leftArm.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F) * 2.0F * limbAmount * 0.5F;
            this.leftArm.rotateAngleY = 0.0F;
            this.leftArm.rotateAngleZ = 0.0F;
            this.rightLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F) * 1.4F * limbAmount * 0.5F;
            this.rightLeg.rotateAngleY = 0.0F;
            this.rightLeg.rotateAngleZ = 0.0F;
            this.leftLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F + PI) * 1.4F * limbAmount * 0.5F;
            this.leftLeg.rotateAngleY = 0.0F;
            this.leftLeg.rotateAngleZ = 0.0F;
        }
        EntityModIllager.ArmPose pose = this.armPose;
        switch (pose) {
            case ATTACKING:
                if (this.mainHandEmpty) {
                    animateZombieArms(this.onGround);
                    bobArms(age);
                } else {
                    swingWeaponDown(this.onGround, age);
                }
                break;
            case SPELLCASTING:
                this.rightArm.rotationPointZ = 0.0F;
                this.rightArm.rotationPointX = -5.0F;
                this.leftArm.rotationPointZ = 0.0F;
                this.leftArm.rotationPointX = 5.0F;
                this.rightArm.rotateAngleX = MathHelper.cos(age * 0.6662F) * 0.25F;
                this.leftArm.rotateAngleX = MathHelper.cos(age * 0.6662F) * 0.25F;
                this.rightArm.rotateAngleZ = PI * 3.0F / 4.0F;
                this.leftArm.rotateAngleZ = -PI * 3.0F / 4.0F;
                this.rightArm.rotateAngleY = 0.0F;
                this.leftArm.rotateAngleY = 0.0F;
                break;
            case BOW_AND_ARROW:
                this.rightArm.rotateAngleY = -0.1F + this.head.rotateAngleY;
                this.rightArm.rotateAngleX = -PI / 2.0F + this.head.rotateAngleX;
                this.leftArm.rotateAngleX = -0.9424779F + this.head.rotateAngleX;
                this.leftArm.rotateAngleY = this.head.rotateAngleY - 0.4F;
                this.leftArm.rotateAngleZ = PI / 2.0F;
                break;
            case CROSSBOW_HOLD:
                // AnimationUtils.animateCrossbowHold, the right arm holding
                this.rightArm.rotateAngleY = -0.3F + this.head.rotateAngleY;
                this.leftArm.rotateAngleY = 0.6F + this.head.rotateAngleY;
                this.rightArm.rotateAngleX = -PI / 2.0F + this.head.rotateAngleX + 0.1F;
                this.leftArm.rotateAngleX = -1.5F + this.head.rotateAngleX;
                break;
            case CROSSBOW_CHARGE: {
                // AnimationUtils.animateCrossbowCharge, the right arm holding, the left pulling
                this.rightArm.rotateAngleY = -0.8F;
                this.rightArm.rotateAngleX = -0.97079635F;
                this.leftArm.rotateAngleX = this.rightArm.rotateAngleX;
                float max = this.maxCrossbowChargeDuration;
                float lerpAlpha = max > 0.0F ? Math.max(0.0F, Math.min(this.ticksUsingItem, max)) / max : 0.0F;
                this.leftArm.rotateAngleY = 0.4F + lerpAlpha * (0.85F - 0.4F);
                this.leftArm.rotateAngleX = this.leftArm.rotateAngleX
                    + lerpAlpha * (-PI / 2.0F - this.leftArm.rotateAngleX);
                break;
            }
            case CELEBRATING:
                this.rightArm.rotationPointZ = 0.0F;
                this.rightArm.rotationPointX = -5.0F;
                this.rightArm.rotateAngleX = MathHelper.cos(age * 0.6662F) * 0.05F;
                this.rightArm.rotateAngleZ = 2.670354F;
                this.rightArm.rotateAngleY = 0.0F;
                this.leftArm.rotationPointZ = 0.0F;
                this.leftArm.rotationPointX = 5.0F;
                this.leftArm.rotateAngleX = MathHelper.cos(age * 0.6662F) * 0.05F;
                this.leftArm.rotateAngleZ = -PI * 3.0F / 4.0F;
                this.leftArm.rotateAngleY = 0.0F;
                break;
            default:
                break;
        }
        boolean crossedArms = pose == EntityModIllager.ArmPose.CROSSED;
        this.arms.showModel = crossedArms;
        this.leftArm.showModel = !crossedArms;
        this.rightArm.showModel = !crossedArms;
    }

    private static void resetArm(ModelRenderer arm, float x) {
        arm.rotationPointX = x;
        arm.rotationPointY = 2.0F;
        arm.rotationPointZ = 0.0F;
    }

    /** AnimationUtils.animateZombieArms (aggressive, not a baby: the arms raised). */
    private void animateZombieArms(float swing) {
        float armDrop = -PI / 1.5F;
        float attackYRotModifier = MathHelper.sin(swing * PI);
        float attackXRotModifier = MathHelper.sin((1.0F - (1.0F - swing) * (1.0F - swing)) * PI);
        float xRot = armDrop + attackYRotModifier * 1.2F - attackXRotModifier * 0.4F;
        float yRot = 0.1F - attackYRotModifier * 0.6F;
        this.rightArm.rotateAngleX = xRot;
        this.rightArm.rotateAngleY = -yRot;
        this.rightArm.rotateAngleZ = 0.0F;
        this.leftArm.rotateAngleX = xRot;
        this.leftArm.rotateAngleY = yRot;
        this.leftArm.rotateAngleZ = 0.0F;
    }

    /** AnimationUtils.swingWeaponDown (the right arm the main one), with bobArms. */
    private void swingWeaponDown(float attackTime, float age) {
        float attack2 = MathHelper.sin(attackTime * PI);
        float attack = MathHelper.sin((1.0F - (1.0F - attackTime) * (1.0F - attackTime)) * PI);
        this.rightArm.rotateAngleZ = 0.0F;
        this.leftArm.rotateAngleZ = 0.0F;
        this.rightArm.rotateAngleY = PI / 20.0F;
        this.leftArm.rotateAngleY = -PI / 20.0F;
        this.rightArm.rotateAngleX = -1.8849558F + MathHelper.cos(age * 0.09F) * 0.15F;
        this.leftArm.rotateAngleX = MathHelper.cos(age * 0.19F) * 0.5F;
        this.rightArm.rotateAngleX += attack2 * 2.2F - attack * 0.4F;
        this.leftArm.rotateAngleX += attack2 * 1.2F - attack * 0.4F;
        bobArms(age);
    }

    /** AnimationUtils.bobArms. */
    private void bobArms(float age) {
        bob(this.rightArm, age, 1.0F);
        bob(this.leftArm, age, -1.0F);
    }

    private static void bob(ModelRenderer part, float age, float scale) {
        part.rotateAngleZ += scale * (MathHelper.cos(age * 0.09F) * 0.05F + 0.05F);
        part.rotateAngleX += scale * (MathHelper.sin(age * 0.067F) * 0.05F);
    }
}
