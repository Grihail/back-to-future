package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.futureold.entity.EntityBee;

/** Bee models, adult and baby: wings beat in flight, calm bees bob, angry ones roll. */
public class ModelBee extends ModelBase {

    private final boolean baby;
    private final ModelRenderer bone;
    private final ModelRenderer body;
    private final ModelRenderer stinger;
    private final ModelRenderer rightWing;
    private final ModelRenderer leftWing;
    private final ModelRenderer frontLeg;
    private final ModelRenderer midLeg;
    private final ModelRenderer backLeg;
    private ModelRenderer leftAntenna;
    private ModelRenderer rightAntenna;
    /** The bee's pose's partial tick (the renderer sets it). */
    float partial;

    public ModelBee(boolean baby) {
        this.baby = baby;
        if (!baby) {
            this.textureWidth = 64;
            this.textureHeight = 64;
            this.bone = part(0.0F, 19.0F, 0.0F);
            this.body = new ModelRenderer(this, 0, 0);
            this.body.addBox(-3.5F, -4.0F, -5.0F, 7, 7, 10);
            this.bone.addChild(this.body);
            this.stinger = new ModelRenderer(this, 26, 7);
            this.stinger.addBox(0.0F, -1.0F, 5.0F, 0, 1, 2);
            this.body.addChild(this.stinger);
            this.leftAntenna = new ModelRenderer(this, 2, 0);
            this.leftAntenna.setRotationPoint(0.0F, -2.0F, -5.0F);
            this.leftAntenna.addBox(1.5F, -2.0F, -3.0F, 1, 2, 3);
            this.body.addChild(this.leftAntenna);
            this.rightAntenna = new ModelRenderer(this, 2, 3);
            this.rightAntenna.setRotationPoint(0.0F, -2.0F, -5.0F);
            this.rightAntenna.addBox(-2.5F, -2.0F, -3.0F, 1, 2, 3);
            this.body.addChild(this.rightAntenna);
            this.rightWing = new ModelRenderer(this, 0, 18);
            this.rightWing.setRotationPoint(-1.5F, -4.0F, -3.0F);
            this.rightWing.addBox(-9.0F, 0.0F, 0.0F, 9, 0, 6, 0.001F);
            this.bone.addChild(this.rightWing);
            this.leftWing = new ModelRenderer(this, 0, 18);
            this.leftWing.mirror = true;
            this.leftWing.setRotationPoint(1.5F, -4.0F, -3.0F);
            this.leftWing.addBox(0.0F, 0.0F, 0.0F, 9, 0, 6, 0.001F);
            this.bone.addChild(this.leftWing);
            this.frontLeg = leg(26, 1, -5.0F, 7, 2, 1.5F, 3.0F, -2.0F);
            this.midLeg = leg(26, 3, -5.0F, 7, 2, 1.5F, 3.0F, 0.0F);
            this.backLeg = leg(26, 5, -5.0F, 7, 2, 1.5F, 3.0F, 2.0F);
        } else {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.bone = part(0.0F, 19.6667F, -1.8567F);
            this.bone.setTextureOffset(6, 12)
                .addBox(1.0F, -1.6667F, -2.1633F, 1, 2, 2);
            this.bone.setTextureOffset(0, 12)
                .addBox(-2.0F, -1.6667F, -2.1933F, 1, 2, 2);
            this.body = new ModelRenderer(this, 0, 0);
            this.body.setRotationPoint(0.0F, 1.3333F, 2.3567F);
            this.body.addBox(-2.0F, -2.0F, -2.5F, 4, 4, 5);
            this.bone.addChild(this.body);
            this.stinger = new ModelRenderer(this, 13, 2);
            this.stinger.setRotationPoint(0.0F, 0.5F, 2.5F);
            this.stinger.addBox(0.0F, -0.5F, 0.0F, 0, 1, 1);
            this.body.addChild(this.stinger);
            this.rightWing = new ModelRenderer(this, 3, 9);
            this.rightWing.setRotationPoint(-1.0F, -0.6667F, 0.8567F);
            this.rightWing.addBox(-3.0F, 0.0F, 0.0F, 3, 0, 3);
            this.bone.addChild(this.rightWing);
            this.leftWing = new ModelRenderer(this, -3, 9);
            this.leftWing.mirror = true;
            this.leftWing.setRotationPoint(1.0F, -0.6667F, 0.8567F);
            this.leftWing.addBox(0.0F, 0.0F, 0.0F, 3, 0, 3);
            this.bone.addChild(this.leftWing);
            this.frontLeg = leg(13, 0, -1.5F, 3, 1, 0.0F, 3.3333F, 1.8567F);
            this.midLeg = leg(13, 1, -1.5F, 3, 1, 0.0F, 3.3333F, 2.8567F);
            this.backLeg = leg(13, 2, -1.5F, 3, 1, 0.0F, 3.3333F, 3.8567F);
        }
        resetPose();
    }

    private ModelRenderer part(float x, float y, float z) {
        ModelRenderer r = new ModelRenderer(this);
        r.setRotationPoint(x, y, z);
        return r;
    }

    private ModelRenderer leg(int u, int v, float x0, int w, int h, float px, float py, float pz) {
        ModelRenderer r = new ModelRenderer(this, u, v);
        r.setRotationPoint(px, py, pz);
        r.addBox(x0, 0.0F, 0.0F, w, h, 0);
        this.bone.addChild(r);
        return r;
    }

    /** ModelPart.resetPose: the parts' poses of the layer. */
    private void resetPose() {
        if (this.baby) {
            this.bone.setRotationPoint(0.0F, 19.6667F, -1.8567F);
            this.rightWing.rotateAngleX = 0.2182F;
            this.rightWing.rotateAngleY = 0.3491F;
            this.leftWing.rotateAngleX = 0.2182F;
            this.leftWing.rotateAngleY = -0.3491F;
        } else {
            this.bone.setRotationPoint(0.0F, 19.0F, 0.0F);
            this.rightWing.rotateAngleX = 0.0F;
            this.rightWing.rotateAngleY = -0.2618F;
            this.leftWing.rotateAngleX = 0.0F;
            this.leftWing.rotateAngleY = 0.2618F;
            this.leftAntenna.rotateAngleX = 0.0F;
            this.rightAntenna.rotateAngleX = 0.0F;
        }
        this.bone.rotateAngleX = 0.0F;
        this.rightWing.rotateAngleZ = 0.0F;
        this.leftWing.rotateAngleZ = 0.0F;
        this.frontLeg.rotateAngleX = 0.0F;
        this.midLeg.rotateAngleX = 0.0F;
        this.backLeg.rotateAngleX = 0.0F;
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        setupAnim((EntityBee) entity, ageInTicks);
        this.bone.render(scale);
    }

    private void setupAnim(EntityBee bee, float ageInTicks) {
        resetPose();
        boolean onGround = bee.onGround
            && bee.motionX * bee.motionX + bee.motionY * bee.motionY + bee.motionZ * bee.motionZ < 1.0E-7D;
        this.stinger.showModel = !bee.hasStung();
        if (!onGround) {
            float speed = ageInTicks * 120.32113F * (float) (Math.PI / 180.0D);
            this.rightWing.rotateAngleY = 0.0F;
            this.rightWing.rotateAngleZ = MathHelper.cos(speed) * (float) Math.PI * 0.15F;
            this.leftWing.rotateAngleX = this.rightWing.rotateAngleX;
            this.leftWing.rotateAngleY = this.rightWing.rotateAngleY;
            this.leftWing.rotateAngleZ = -this.rightWing.rotateAngleZ;
            this.frontLeg.rotateAngleX = (float) (Math.PI / 4);
            this.midLeg.rotateAngleX = (float) (Math.PI / 4);
            this.backLeg.rotateAngleX = (float) (Math.PI / 4);
        }
        if (!bee.isAngry() && !onGround) {
            float speed = MathHelper.cos(ageInTicks * 0.18F);
            this.bone.rotateAngleX = 0.1F + speed * (float) Math.PI * 0.025F;
            this.bone.rotationPointY = this.bone.rotationPointY - MathHelper.cos(ageInTicks * 0.18F) * 0.9F;
            this.frontLeg.rotateAngleX = -speed * (float) Math.PI * 0.1F + (float) (Math.PI / 8);
            this.backLeg.rotateAngleX = -speed * (float) Math.PI * 0.05F + (float) (Math.PI / 4);
            if (!this.baby) {
                this.leftAntenna.rotateAngleX = speed * (float) Math.PI * 0.03F;
                this.rightAntenna.rotateAngleX = speed * (float) Math.PI * 0.03F;
            }
        }
        float rollAmount = bee.getRollAmount(this.partial);
        if (rollAmount > 0.0F) {
            // Mth.rotLerpRad
            float from = this.bone.rotateAngleX;
            float diff = 3.0915928F - from;
            while (diff < -(float) Math.PI) {
                diff += (float) (Math.PI * 2);
            }
            while (diff >= (float) Math.PI) {
                diff -= (float) (Math.PI * 2);
            }
            this.bone.rotateAngleX = from + rollAmount * diff;
        }
    }

    /** 26.3's BeeStingerModel: two crossed quads 2 by 1 (bee_stinger.png, 16 by 16). */
    public static final class Stinger extends ModelBase {

        private final ModelRenderer cross1;
        private final ModelRenderer cross2;

        public Stinger() {
            this.textureWidth = 16;
            this.textureHeight = 16;
            this.cross1 = new ModelRenderer(this, 0, 0);
            this.cross1.addBox(-1.0F, -0.5F, 0.0F, 2, 1, 0);
            this.cross1.rotateAngleX = (float) (Math.PI / 4);
            this.cross2 = new ModelRenderer(this, 0, 0);
            this.cross2.addBox(-1.0F, -0.5F, 0.0F, 2, 1, 0);
            this.cross2.rotateAngleX = (float) (Math.PI * 3.0D / 4.0D);
        }

        public void render(float scale) {
            this.cross1.render(scale);
            this.cross2.render(scale);
        }
    }
}
