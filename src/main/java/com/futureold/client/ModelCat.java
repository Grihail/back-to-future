package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import com.futureold.entity.EntityCat;

/** 26.3's cat models, adult and baby, with their poses; the ocelot uses the same meshes unscaled. */
public class ModelCat extends ModelBase {

    private static final float PI = (float) Math.PI;

    private final boolean baby;
    /** The root's pose: its scale and its offset (MeshTransformer.scaling). */
    private final float rootScale;
    private final float rootY;
    private final ModelRenderer head;
    private final ModelRenderer body;
    private final ModelRenderer tail1;
    private final ModelRenderer tail2;
    private final ModelRenderer leftHindLeg;
    private final ModelRenderer rightHindLeg;
    private final ModelRenderer leftFrontLeg;
    private final ModelRenderer rightFrontLeg;
    private final ModelRenderer[] parts;
    private final float[][] defaults;
    /** The cat's pose's partial tick (the renderer sets it). */
    float partial;
    /** The pose of the feline drawn (FelineRenderState): the cat's, an ocelot's none. */
    private boolean sitting;
    private float lieDown;
    private float lieDownTail;
    private float relax;

    public ModelCat(boolean baby, boolean collar) {
        this(baby, collar, false);
    }

    /** @param ocelot the ocelot's models: the adult's mesh not scaled to 0.8 (AdultOcelotModel) */
    public ModelCat(boolean baby, boolean collar, boolean ocelot) {
        this.baby = baby;
        float scale = baby ? collar ? 1.01F : 1.0F : ocelot ? 1.0F : 0.8F;
        this.rootScale = scale;
        this.rootY = 24.016F * (1.0F - scale);
        if (!baby) {
            float g = collar ? 0.01F : 0.0F;
            this.textureWidth = 64;
            this.textureHeight = 32;
            this.head = part(0.0F, 15.0F, -9.0F);
            this.head.setTextureOffset(0, 0)
                .addBox(-2.5F, -2.0F, -3.0F, 5, 4, 5, g);
            this.head.setTextureOffset(0, 24)
                .addBox(-1.5F, -0.001F, -4.0F, 3, 2, 2, g);
            this.head.setTextureOffset(0, 10)
                .addBox(-2.0F, -3.0F, 0.0F, 1, 1, 2, g);
            this.head.setTextureOffset(6, 10)
                .addBox(1.0F, -3.0F, 0.0F, 1, 1, 2, g);
            this.body = part(0.0F, 12.0F, -10.0F);
            this.body.rotateAngleX = PI / 2;
            this.body.setTextureOffset(20, 0)
                .addBox(-2.0F, 3.0F, -8.0F, 4, 16, 6, g);
            this.tail1 = part(0.0F, 15.0F, 8.0F);
            this.tail1.rotateAngleX = 0.9F;
            this.tail1.setTextureOffset(0, 15)
                .addBox(-0.5F, 0.0F, 0.0F, 1, 8, 1, g);
            this.tail2 = part(0.0F, 20.0F, 14.0F);
            this.tail2.setTextureOffset(4, 15)
                .addBox(-0.5F, 0.0F, 0.0F, 1, 8, 1, -0.02F);
            this.leftHindLeg = part(1.1F, 18.0F, 5.0F);
            this.leftHindLeg.setTextureOffset(8, 13)
                .addBox(-1.0F, 0.0F, 1.0F, 2, 6, 2, g);
            this.rightHindLeg = part(-1.1F, 18.0F, 5.0F);
            this.rightHindLeg.setTextureOffset(8, 13)
                .addBox(-1.0F, 0.0F, 1.0F, 2, 6, 2, g);
            this.leftFrontLeg = part(1.2F, 14.1F, -5.0F);
            this.leftFrontLeg.setTextureOffset(40, 0)
                .addBox(-1.0F, 0.0F, 0.0F, 2, 10, 2, g);
            this.rightFrontLeg = part(-1.2F, 14.1F, -5.0F);
            this.rightFrontLeg.setTextureOffset(40, 0)
                .addBox(-1.0F, 0.0F, 0.0F, 2, 10, 2, g);
        } else {
            this.textureWidth = 32;
            this.textureHeight = 32;
            this.head = part(0.0F, 20.0F, -3.125F);
            this.head.setTextureOffset(0, 0)
                .addBox(-2.5F, -3.0F, -2.875F, 5, 4, 4);
            this.head.setTextureOffset(18, 0)
                .addBox(-2.0F, -4.0F, -0.875F, 1, 1, 2);
            this.head.setTextureOffset(24, 0)
                .addBox(1.0F, -4.0F, -0.875F, 1, 1, 2);
            this.head.setTextureOffset(18, 3)
                .addBox(-1.5F, -1.0F, -3.875F, 3, 2, 1);
            this.leftFrontLeg = part(1.0F, 22.0F, -1.5F);
            this.leftFrontLeg.setTextureOffset(18, 18)
                .addBox(-0.5F, 0.0F, -1.0F, 1, 2, 2);
            this.rightFrontLeg = part(-1.0F, 22.0F, -1.5F);
            this.rightFrontLeg.setTextureOffset(12, 18)
                .addBox(-0.5F, 0.0F, -1.0F, 1, 2, 2);
            this.leftHindLeg = part(1.0F, 22.0F, 2.5F);
            this.leftHindLeg.setTextureOffset(18, 22)
                .addBox(-0.5F, 0.0F, -1.0F, 1, 2, 2);
            this.body = part(0.0F, 20.5F, 0.5F);
            this.body.setTextureOffset(0, 8)
                .addBox(-2.0F, -1.5F, -3.5F, 4, 3, 7);
            this.rightHindLeg = part(-1.0F, 22.0F, 2.5F);
            this.rightHindLeg.setTextureOffset(12, 22)
                .addBox(-0.5F, 0.0F, -1.0F, 1, 2, 2);
            this.tail1 = part(0.0F, 19.107F, 3.9151F);
            this.tail1.rotateAngleX = -0.567232F;
            this.tail1.setTextureOffset(0, 18)
                .addBox(-0.5F, -0.107F, 0.0849F, 1, 1, 5);
            this.tail2 = part(0.0F, 0.0F, 0.0F);
        }
        this.parts = new ModelRenderer[] { this.head, this.body, this.tail1, this.tail2, this.leftHindLeg,
            this.rightHindLeg, this.leftFrontLeg, this.rightFrontLeg };
        this.defaults = new float[this.parts.length][];
        for (int i = 0; i < this.parts.length; i++) {
            ModelRenderer p = this.parts[i];
            this.defaults[i] = new float[] { p.rotationPointX, p.rotationPointY, p.rotationPointZ, p.rotateAngleX,
                p.rotateAngleY, p.rotateAngleZ };
        }
    }

    private ModelRenderer part(float x, float y, float z) {
        ModelRenderer r = new ModelRenderer(this);
        r.setRotationPoint(x, y, z);
        return r;
    }

    /** ModelPart.resetPose: the parts' poses of the layer. */
    private void resetPose() {
        for (int i = 0; i < this.parts.length; i++) {
            ModelRenderer p = this.parts[i];
            float[] d = this.defaults[i];
            p.setRotationPoint(d[0], d[1], d[2]);
            p.rotateAngleX = d[3];
            p.rotateAngleY = d[4];
            p.rotateAngleZ = d[5];
        }
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw,
        float headPitch, float scale) {
        resetPose();
        EntityLivingBase cat = (EntityLivingBase) entity;
        if (entity instanceof EntityCat) {
            EntityCat c = (EntityCat) entity;
            this.sitting = c.isInSittingPose();
            this.lieDown = c.getLieDownAmount(this.partial);
            this.lieDownTail = c.getLieDownAmountTail(this.partial);
            this.relax = c.getRelaxStateOneAmount(this.partial);
        } else {
            this.sitting = false;
            this.lieDown = 0.0F;
            this.lieDownTail = 0.0F;
            this.relax = 0.0F;
        }
        if (this.baby) {
            setupBabyAnim(cat, limbSwing, limbSwingAmount, headYaw, headPitch);
        } else {
            setupAdultAnim(cat, limbSwing, limbSwingAmount, headYaw, headPitch);
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, this.rootY * scale, 0.0F);
        GL11.glScalef(this.rootScale, this.rootScale, this.rootScale);
        for (ModelRenderer p : this.parts) {
            p.render(scale);
        }
        GL11.glPopMatrix();
    }

    /** Mth.rotLerp (in degrees' wrap, as 26.3 uses it for radians too). */
    private static float rotLerp(float a, float from, float to) {
        return from + a * MathHelper.wrapAngleTo180_float(to - from);
    }

    private void setupWalk(EntityLivingBase cat, float pos, float speed, boolean sitting) {
        if (sitting) {
            return;
        }
        if (cat.isSprinting()) {
            this.leftHindLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F) * speed;
            this.rightHindLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F + 0.3F) * speed;
            this.leftFrontLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F + PI + 0.3F) * speed;
            this.rightFrontLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F + PI) * speed;
            this.tail2.rotateAngleX = 1.7278761F + PI / 10 * MathHelper.cos(pos) * speed;
        } else {
            this.leftHindLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F) * speed;
            this.rightHindLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F + PI) * speed;
            this.leftFrontLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F + PI) * speed;
            this.rightFrontLeg.rotateAngleX = MathHelper.cos(pos * 0.6662F) * speed;
            if (!cat.isSneaking()) {
                this.tail2.rotateAngleX = 1.7278761F + PI / 4 * MathHelper.cos(pos) * speed;
            } else {
                this.tail2.rotateAngleX = 1.7278761F + 0.47123894F * MathHelper.cos(pos) * speed;
            }
        }
    }

    /** The crouching or running tail, and the head (both models alike). */
    private void setupTailAndHead(EntityLivingBase cat, float ageScale, float headYaw, float headPitch) {
        if (cat.isSneaking()) {
            this.body.rotationPointY += 1.0F * ageScale;
            this.head.rotationPointY += 2.0F * ageScale;
            this.tail1.rotationPointY += 1.0F * ageScale;
            this.tail2.rotationPointY += -4.0F * ageScale;
            this.tail2.rotationPointZ += 2.0F * ageScale;
            this.tail1.rotateAngleX = PI / 2;
            this.tail2.rotateAngleX = PI / 2;
        } else if (cat.isSprinting()) {
            this.tail2.rotationPointY = this.tail1.rotationPointY;
            this.tail2.rotationPointZ += 2.0F * ageScale;
            this.tail1.rotateAngleX = PI / 2;
            this.tail2.rotateAngleX = PI / 2;
        }
        this.head.rotateAngleX = headPitch * (PI / 180.0F);
        this.head.rotateAngleY = headYaw * (PI / 180.0F);
    }

    /** AdultFelineModel.setupAnim. */
    private void setupAdultAnim(EntityLivingBase cat, float pos, float speed, float headYaw, float headPitch) {
        float ageScale = 1.0F;
        boolean sitting = this.sitting;
        setupTailAndHead(cat, ageScale, headYaw, headPitch);
        if (!sitting) {
            this.body.rotateAngleX = PI / 2;
        }
        setupWalk(cat, pos, speed, sitting);
        if (sitting) {
            this.body.rotateAngleX = PI / 4;
            this.body.rotationPointY += -4.0F * ageScale;
            this.body.rotationPointZ += 5.0F * ageScale;
            this.head.rotationPointY += -3.3F * ageScale;
            this.head.rotationPointZ += 1.0F * ageScale;
            this.tail1.rotationPointY += 8.0F * ageScale;
            this.tail1.rotationPointZ += -2.0F * ageScale;
            this.tail2.rotationPointY += 2.0F * ageScale;
            this.tail2.rotationPointZ += -0.8F * ageScale;
            this.tail1.rotateAngleX = 1.7278761F;
            this.tail2.rotateAngleX = 2.670354F;
            this.leftFrontLeg.rotateAngleX = -PI / 20;
            this.leftFrontLeg.rotationPointY += 2.0F * ageScale;
            this.leftFrontLeg.rotationPointZ -= 2.0F * ageScale;
            this.rightFrontLeg.rotateAngleX = -PI / 20;
            this.rightFrontLeg.rotationPointY += 2.0F * ageScale;
            this.rightFrontLeg.rotationPointZ -= 2.0F * ageScale;
            this.leftHindLeg.rotateAngleX = -PI / 2;
            this.leftHindLeg.rotationPointY += 3.0F * ageScale;
            this.leftHindLeg.rotationPointZ -= 4.0F * ageScale;
            this.rightHindLeg.rotateAngleX = -PI / 2;
            this.rightHindLeg.rotationPointY += 3.0F * ageScale;
            this.rightHindLeg.rotationPointZ -= 4.0F * ageScale;
        }
        float lieDown = this.lieDown;
        if (lieDown > 0.0F) {
            this.head.rotateAngleZ = rotLerp(lieDown, this.head.rotateAngleZ, -1.2707963F);
            this.head.rotateAngleY = rotLerp(lieDown, this.head.rotateAngleY, 1.2707963F);
            this.leftFrontLeg.rotateAngleX = -1.2707963F;
            this.rightFrontLeg.rotateAngleX = -0.47079635F;
            this.rightFrontLeg.rotateAngleZ = -0.2F;
            this.rightFrontLeg.rotationPointX += ageScale;
            this.leftHindLeg.rotateAngleX = -0.4F;
            this.rightHindLeg.rotateAngleX = 0.5F;
            this.rightHindLeg.rotateAngleZ = -0.5F;
            this.rightHindLeg.rotationPointX += 0.8F * ageScale;
            this.rightHindLeg.rotationPointY += 2.0F * ageScale;
            float tail = this.lieDownTail;
            this.tail1.rotateAngleX = rotLerp(tail, this.tail1.rotateAngleX, 0.8F);
            this.tail2.rotateAngleX = rotLerp(tail, this.tail2.rotateAngleX, -0.4F);
        }
        float relax = this.relax;
        if (relax > 0.0F) {
            this.head.rotateAngleX = rotLerp(relax, this.head.rotateAngleX, -0.58177644F);
        }
    }

    /** BabyFelineModel.setupAnim. */
    private void setupBabyAnim(EntityLivingBase cat, float pos, float speed, float headYaw, float headPitch) {
        float ageScale = 0.5F;
        boolean sitting = this.sitting;
        setupTailAndHead(cat, ageScale, headYaw, headPitch);
        setupWalk(cat, pos, speed, sitting);
        if (sitting) {
            this.body.rotateAngleX += -0.43633232F;
            this.body.rotationPointY++;
            this.head.rotationPointZ += 0.75F;
            this.tail1.rotateAngleX += 0.5454154F;
            this.tail1.rotationPointY += 4.0F;
            this.tail1.rotationPointZ -= 0.9F;
            this.leftHindLeg.rotationPointZ -= 0.9F;
            this.rightHindLeg.rotationPointZ -= 0.9F;
        }
        float lieDown = this.lieDown;
        if (lieDown > 0.0F) {
            this.body.rotationPointX++;
            this.head.rotateAngleX = rotLerp(lieDown, this.head.rotateAngleX, PI / 18);
            this.head.rotateAngleZ = rotLerp(lieDown, this.head.rotateAngleZ, -PI * 5.0F / 12.0F);
            this.head.rotationPointX++;
            this.head.rotationPointY += 0.75F;
            this.head.rotationPointZ -= 0.5F;
            this.rightFrontLeg.rotateAngleX = -PI / 4;
            this.rightFrontLeg.rotationPointX += 3.5F;
            this.rightFrontLeg.rotationPointY -= 0.5F;
            this.leftFrontLeg.rotateAngleX = -PI / 2;
            this.leftFrontLeg.rotationPointX++;
            this.leftFrontLeg.rotationPointY--;
            this.leftFrontLeg.rotationPointZ -= 2.0F;
            this.rightHindLeg.rotateAngleX = PI * 2.0F / 9.0F;
            this.rightHindLeg.rotateAngleY = PI / 9;
            this.rightHindLeg.rotateAngleZ = -PI / 9;
            this.rightHindLeg.rotationPointX += 2.5F;
            this.rightHindLeg.rotationPointY -= 0.25F;
            this.rightHindLeg.rotationPointZ += 0.5F;
            this.leftHindLeg.rotationPointX++;
            this.leftHindLeg.rotationPointZ--;
            float tail = this.lieDownTail;
            this.tail1.rotateAngleX = this.tail1.rotateAngleX + rotLerp(tail, this.tail1.rotateAngleX, -PI / 6);
            this.tail1.rotateAngleY = this.tail1.rotateAngleY + rotLerp(tail, this.tail1.rotateAngleY, 0.0F);
            this.tail1.rotateAngleZ = this.tail1.rotateAngleZ + rotLerp(tail, this.tail1.rotateAngleZ, -PI / 18);
            this.tail1.rotationPointX++;
            this.tail1.rotationPointY += 0.5F;
            this.tail1.rotationPointZ -= 0.25F;
        }
        float relax = this.relax;
        if (relax > 0.0F) {
            this.head.rotateAngleX = rotLerp(relax, this.head.rotateAngleX, -0.58177644F);
        }
    }
}
