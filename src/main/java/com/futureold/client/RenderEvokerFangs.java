package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityEvokerFangs;

/** Evoker fangs: hidden until they bite, then the jaws snap shut and sink. */
public class RenderEvokerFangs extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/illager/evoker_fangs.png");

    private final Model model = new Model();

    public RenderEvokerFangs() {
        this.shadowSize = 0.0F;
    }

    @Override
    public void doRender(Entity e, double x, double y, double z, float yaw, float partial) {
        float biteProgress = ((EntityEvokerFangs) e).getAnimationProgress(partial);
        if (biteProgress == 0.0F) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glRotatef(90.0F - e.rotationYaw, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        GL11.glTranslatef(0.0F, -1.501F, 0.0F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        bindEntityTexture(e);
        this.model.render(biteProgress);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity e) {
        return TEXTURE;
    }

    /** EvokerFangsModel. */
    private static final class Model extends ModelBase {

        private final ModelRenderer base;
        private final ModelRenderer upperJaw;
        private final ModelRenderer lowerJaw;

        Model() {
            this.textureWidth = 64;
            this.textureHeight = 32;
            this.base = new ModelRenderer(this, 0, 0);
            this.base.addBox(0.0F, 0.0F, 0.0F, 10, 12, 10);
            this.upperJaw = new ModelRenderer(this, 40, 0);
            this.upperJaw.addBox(0.0F, 0.0F, 0.0F, 4, 14, 8);
            this.upperJaw.setRotationPoint(6.5F, 0.0F, 1.0F);
            this.base.addChild(this.upperJaw);
            this.lowerJaw = new ModelRenderer(this, 40, 0);
            this.lowerJaw.addBox(0.0F, 0.0F, 0.0F, 4, 14, 8);
            this.lowerJaw.setRotationPoint(3.5F, 0.0F, 9.0F);
            this.lowerJaw.rotateAngleY = (float) Math.PI;
            this.base.addChild(this.lowerJaw);
        }

        /** setupAnim, then the root (24 - 20 times its scale down, at that scale) and the base. */
        void render(float biteProgress) {
            float biteAmount = Math.min(biteProgress * 2.0F, 1.0F);
            biteAmount = 1.0F - biteAmount * biteAmount * biteAmount;
            this.upperJaw.rotateAngleZ = (float) Math.PI - biteAmount * 0.35F * (float) Math.PI;
            this.lowerJaw.rotateAngleZ = (float) Math.PI + biteAmount * 0.35F * (float) Math.PI;
            this.base.setRotationPoint(
                -5.0F,
                24.0F - (biteProgress + MathHelper.sin(biteProgress * 2.7F)) * 7.2F,
                -5.0F);
            float preScale = 1.0F;
            if (biteProgress > 0.9F) {
                preScale *= (1.0F - biteProgress) / 0.1F;
            }
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, (24.0F - 20.0F * preScale) / 16.0F, 0.0F);
            GL11.glScalef(preScale, preScale, preScale);
            this.base.render(0.0625F);
            GL11.glPopMatrix();
        }
    }
}
