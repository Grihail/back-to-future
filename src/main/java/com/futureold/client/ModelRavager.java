package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/** Ravager model with bite, stun and roar poses. */
public class ModelRavager extends ModelBase {

    private static final float PI = (float) Math.PI;

    private final ModelRenderer neck;
    private final ModelRenderer head;
    private final ModelRenderer mouth;
    private final ModelRenderer body;
    private final ModelRenderer rightHindLeg;
    private final ModelRenderer leftHindLeg;
    private final ModelRenderer rightFrontLeg;
    private final ModelRenderer leftFrontLeg;

    // the render state (RavagerRenderState)
    private float stunnedTicksRemaining;
    private float attackTicksRemaining;
    private float roarAnimation;

    public ModelRavager() {
        this.textureWidth = 128;
        this.textureHeight = 128;
        this.neck = new ModelRenderer(this, 68, 73);
        this.neck.addBox(-5.0F, -1.0F, -18.0F, 10, 10, 18);
        this.neck.setRotationPoint(0.0F, -7.0F, 5.5F);
        this.head = new ModelRenderer(this, 0, 0);
        this.head.addBox(-8.0F, -20.0F, -14.0F, 16, 20, 16);
        this.head.addBox(-2.0F, -6.0F, -18.0F, 4, 8, 4);
        this.head.setRotationPoint(0.0F, 16.0F, -17.0F);
        this.neck.addChild(this.head);
        ModelRenderer rightHorn = new ModelRenderer(this, 74, 55);
        rightHorn.addBox(0.0F, -14.0F, -2.0F, 2, 14, 4);
        rightHorn.setRotationPoint(-10.0F, -14.0F, -8.0F);
        rightHorn.rotateAngleX = 1.0995574F;
        this.head.addChild(rightHorn);
        ModelRenderer leftHorn = new ModelRenderer(this, 74, 55);
        leftHorn.mirror = true;
        leftHorn.addBox(0.0F, -14.0F, -2.0F, 2, 14, 4);
        leftHorn.setRotationPoint(8.0F, -14.0F, -8.0F);
        leftHorn.rotateAngleX = 1.0995574F;
        this.head.addChild(leftHorn);
        this.mouth = new ModelRenderer(this, 0, 36);
        this.mouth.addBox(-8.0F, 0.0F, -16.0F, 16, 3, 16);
        this.mouth.setRotationPoint(0.0F, -2.0F, 2.0F);
        this.head.addChild(this.mouth);
        this.body = new ModelRenderer(this, 0, 55);
        this.body.addBox(-7.0F, -10.0F, -7.0F, 14, 16, 20);
        this.body.setTextureOffset(0, 91)
            .addBox(-6.0F, 6.0F, -7.0F, 12, 13, 18);
        this.body.setRotationPoint(0.0F, 1.0F, 2.0F);
        this.body.rotateAngleX = PI / 2.0F;
        this.rightHindLeg = leg(96, false, -8.0F, 18.0F);
        this.leftHindLeg = leg(96, true, 8.0F, 18.0F);
        this.rightFrontLeg = leg(64, false, -8.0F, -5.0F);
        this.leftFrontLeg = leg(64, true, 8.0F, -5.0F);
    }

    private ModelRenderer leg(int u, boolean mirror, float x, float z) {
        ModelRenderer leg = new ModelRenderer(this, u, 0);
        leg.mirror = mirror;
        leg.addBox(-4.0F, 0.0F, -4.0F, 8, 37, 8);
        leg.setRotationPoint(x, -13.0F, z);
        return leg;
    }

    /** RavagerRenderer.extractRenderState: the bite and stun left (less the frame's part), the roar's progress. */
    public void setState(com.futureold.entity.EntityRavager e, float partial) {
        this.stunnedTicksRemaining = e.getStunnedTick() > 0 ? e.getStunnedTick() - partial : 0.0F;
        this.attackTicksRemaining = e.getAttackTick() > 0 ? e.getAttackTick() - partial : 0.0F;
        this.roarAnimation = e.getRoarTick() > 0 ? (20 - e.getRoarTick() + partial) / 20.0F : 0.0F;
    }

    @Override
    public void render(Entity e, float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale) {
        setRotationAngles(limbSwing, limbAmount, age, headYaw, headPitch, scale, e);
        this.neck.render(scale);
        this.body.render(scale);
        this.rightHindLeg.render(scale);
        this.leftHindLeg.render(scale);
        this.rightFrontLeg.render(scale);
        this.leftFrontLeg.render(scale);
    }

    /** setupAnim (from the pose of the layer, EntityModel.resetPose). */
    @Override
    public void setRotationAngles(float limbSwing, float limbAmount, float age, float headYaw, float headPitch,
        float scale, Entity e) {
        this.neck.setRotationPoint(0.0F, -7.0F, 5.5F);
        this.neck.rotateAngleX = 0.0F;
        this.mouth.rotateAngleX = 0.0F;
        float stunnedTick = this.stunnedTicksRemaining;
        float attackTick = this.attackTicksRemaining;
        if (attackTick > 0.0F) {
            float headAnim = triangleWave(attackTick, 10.0F);
            float scaled = (1.0F + headAnim) * 0.5F;
            float headPos = scaled * scaled * scaled * 12.0F;
            float yOffset = headPos * MathHelper.sin(this.neck.rotateAngleX);
            this.neck.rotationPointZ = -6.5F + headPos;
            this.neck.rotationPointY = -7.0F - yOffset;
            if (attackTick > 5.0F) {
                this.mouth.rotateAngleX = MathHelper.sin((-4.0F + attackTick) / 4.0F) * PI * 0.4F;
            } else {
                this.mouth.rotateAngleX = PI / 20.0F * MathHelper.sin(PI * attackTick / 10.0F);
            }
        } else {
            float yOffset = -1.0F * MathHelper.sin(this.neck.rotateAngleX);
            this.neck.rotationPointX = 0.0F;
            this.neck.rotationPointY = -7.0F - yOffset;
            this.neck.rotationPointZ = 5.5F;
            boolean isStunned = stunnedTick > 0.0F;
            this.neck.rotateAngleX = isStunned ? 0.21991149F : 0.0F;
            this.mouth.rotateAngleX = PI * (isStunned ? 0.05F : 0.01F);
            if (isStunned) {
                double speed = stunnedTick / 40.0D;
                this.neck.rotationPointX = (float) Math.sin(speed * 10.0D) * 3.0F;
            } else if (this.roarAnimation > 0.0F) {
                float mouthAnim = MathHelper.sin(this.roarAnimation * PI * 0.25F);
                this.mouth.rotateAngleX = PI / 2.0F * mouthAnim;
            }
        }
        this.head.rotateAngleX = headPitch * PI / 180.0F;
        this.head.rotateAngleY = headYaw * PI / 180.0F;
        float legRot = 0.4F * limbAmount;
        this.rightHindLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F) * legRot;
        this.leftHindLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F + PI) * legRot;
        this.rightFrontLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F + PI) * legRot;
        this.leftFrontLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F) * legRot;
    }

    /** Mth.triangleWave. */
    private static float triangleWave(float index, float period) {
        return (Math.abs(index % period - period * 0.5F) - period * 0.25F) / (period * 0.25F);
    }
}
