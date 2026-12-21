package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityPanda;

/** Panda renderer: personality texture, roll, sit and lie poses, and the item it eats. */
public class RenderPanda extends RenderLiving {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[EntityPanda.Gene.values().length];
    private static final ResourceLocation[] BABY_TEXTURES = new ResourceLocation[EntityPanda.Gene.values().length];

    static {
        for (EntityPanda.Gene g : EntityPanda.Gene.values()) {
            boolean normal = g == EntityPanda.Gene.NORMAL;
            TEXTURES[g.ordinal()] = new ResourceLocation(
                FutureOld.MOD_ID,
                "textures/entity/panda/" + (normal ? "panda" : "panda_" + g.serializedName) + ".png");
            BABY_TEXTURES[g.ordinal()] = new ResourceLocation(
                FutureOld.MOD_ID,
                "textures/entity/panda/" + (normal ? "panda_baby" : g.serializedName + "_panda_baby") + ".png");
        }
    }

    private final ModelPanda adult = new ModelPanda(false);
    private final ModelPanda baby = new ModelPanda(true);

    public RenderPanda() {
        super(new ModelPanda(false), 0.9F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        ModelPanda model = entity.isChild() ? this.baby : this.adult;
        model.partialTicks = partial;
        this.mainModel = model;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityPanda panda = (EntityPanda) entity;
        return (panda.isChild() ? BABY_TEXTURES : TEXTURES)[panda.getVariant()
            .ordinal()];
    }

    /** setupRotations: LivingEntityRenderer's, then the roll, the sitting and lying on its back. */
    @Override
    protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float bodyRot, float partial) {
        super.rotateCorpse(entity, ageInTicks, bodyRot, partial);
        EntityPanda panda = (EntityPanda) entity;
        boolean isBaby = panda.isChild();
        float rollTime = panda.rollCounter > 0 ? panda.rollCounter + partial : 0.0F;
        if (rollTime > 0.0F) {
            float rollTransitionTime = rollTime - MathHelper.floor_float(rollTime);
            int rollPos = MathHelper.floor_float(rollTime);
            int nextRollPos = rollPos + 1;
            float y = isBaby ? 0.3F : 0.8F;
            if (rollPos < 8.0F) {
                float thisAngle = 90.0F * rollPos / 7.0F;
                float nextAngle = 90.0F * nextRollPos / 7.0F;
                float angle = getAngle(thisAngle, nextAngle, nextRollPos, rollTransitionTime, 8.0F);
                GL11.glTranslatef(0.0F, (y + 0.2F) * (angle / 90.0F), 0.0F);
                GL11.glRotatef(-angle, 1.0F, 0.0F, 0.0F);
            } else if (rollPos < 16.0F) {
                float internalRollCounter = (rollPos - 8.0F) / 7.0F;
                float thisAngle = 90.0F + 90.0F * internalRollCounter;
                float nextAngle = 90.0F + 90.0F * (nextRollPos - 8.0F) / 7.0F;
                float angle = getAngle(thisAngle, nextAngle, nextRollPos, rollTransitionTime, 16.0F);
                GL11.glTranslatef(0.0F, y + 0.2F + (y - 0.2F) * (angle - 90.0F) / 90.0F, 0.0F);
                GL11.glRotatef(-angle, 1.0F, 0.0F, 0.0F);
            } else if (rollPos < 24.0F) {
                float internalRollCounter = (rollPos - 16.0F) / 7.0F;
                float thisAngle = 180.0F + 90.0F * internalRollCounter;
                float nextAngle = 180.0F + 90.0F * (nextRollPos - 16.0F) / 7.0F;
                float angle = getAngle(thisAngle, nextAngle, nextRollPos, rollTransitionTime, 24.0F);
                GL11.glTranslatef(0.0F, y + y * (270.0F - angle) / 90.0F, 0.0F);
                GL11.glRotatef(-angle, 1.0F, 0.0F, 0.0F);
            } else if (rollPos < 32) {
                float internalRollCounter = (rollPos - 24.0F) / 7.0F;
                float thisAngle = 270.0F + 90.0F * internalRollCounter;
                float nextAngle = 270.0F + 90.0F * (nextRollPos - 24.0F) / 7.0F;
                float angle = getAngle(thisAngle, nextAngle, nextRollPos, rollTransitionTime, 32.0F);
                GL11.glTranslatef(0.0F, y * ((360.0F - angle) / 90.0F), 0.0F);
                GL11.glRotatef(-angle, 1.0F, 0.0F, 0.0F);
            }
        }
        float xRot = panda.prevRotationPitch + (panda.rotationPitch - panda.prevRotationPitch) * partial;
        float sitAmount = panda.getSitAmount(partial);
        if (sitAmount > 0.0F) {
            GL11.glTranslatef(0.0F, 0.8F * sitAmount, 0.0F);
            GL11.glRotatef(xRot + sitAmount * 90.0F, 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(0.0F, -1.0F * sitAmount, 0.0F);
            if (panda.isScared()) {
                // 26.3's shake: its radians as degrees
                float shakeRot = (float) (Math.cos(ageInTicks * 1.25F) * Math.PI * 0.05F);
                GL11.glRotatef(shakeRot, 0.0F, 1.0F, 0.0F);
                if (isBaby) {
                    GL11.glTranslatef(0.0F, 0.8F, 0.55F);
                }
            }
        }
        float lieOnBackAmount = panda.getLieOnBackAmount(partial);
        if (lieOnBackAmount > 0.0F) {
            float y = isBaby ? 0.5F : 1.3F;
            GL11.glTranslatef(0.0F, y * lieOnBackAmount, 0.0F);
            GL11.glRotatef(xRot + lieOnBackAmount * 180.0F, 1.0F, 0.0F, 0.0F);
        }
    }

    private static float getAngle(float thisAngle, float nextAngle, int nextRollPos, float rollTransitionTime,
        float threshold) {
        return nextRollPos < threshold ? thisAngle + rollTransitionTime * (nextAngle - thisAngle) : thisAngle;
    }

    /** PandaHoldsItemLayer, in the model's space. */
    @Override
    protected void renderEquippedItems(EntityLivingBase entity, float partial) {
        EntityPanda panda = (EntityPanda) entity;
        ItemStack item = panda.getHeldItem();
        if (item == null || !panda.isSitting() || panda.isScared()) {
            return;
        }
        float ageInTicks = panda.ticksExisted + partial;
        float z = -0.6F;
        float y = 1.4F;
        if (panda.isEating()) {
            z -= 0.2F * MathHelper.sin(ageInTicks * 0.6F) + 0.2F;
            y -= 0.09F * MathHelper.sin(ageInTicks * 0.6F);
        }
        GL11.glPushMatrix();
        GL11.glTranslatef(0.1F, y, z);
        // ItemDisplayContext.GROUND of a generated item: 2 up, half size, about its middle, read from the front
        GL11.glTranslatef(0.0F, 0.125F, 0.0F);
        GL11.glScalef(0.5F, 0.5F, 0.5F);
        GL11.glTranslatef(0.5F, -0.5F, 1.0F / 32.0F);
        GL11.glScalef(-1.0F, 1.0F, 1.0F);
        RenderManager.instance.itemRenderer.renderItem(panda, item, 0);
        GL11.glPopMatrix();
    }
}
