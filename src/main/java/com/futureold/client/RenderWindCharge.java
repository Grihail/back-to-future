package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.client.anim.ModelPart;

/** Wind charge renderer: a spinning cube inside counter-spinning wind. */
final class RenderWindCharge extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/projectiles/wind_charge.png");

    private final Model model = new Model();

    RenderWindCharge() {
        this.shadowSize = 0.0F;
    }

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        float age = entity.ticksExisted + partial;
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        bindEntityTexture(entity);
        GL11.glMatrixMode(GL11.GL_TEXTURE);
        GL11.glLoadIdentity();
        GL11.glTranslatef(age * 0.03F % 1.0F, 0.0F, 0.0F);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.model.render(age, 0.0625F);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glMatrixMode(GL11.GL_TEXTURE);
        GL11.glLoadIdentity();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }

    /** WindChargeModel. */
    private static final class Model extends ModelBase {

        private static final float ROTATION = 16.0F * (float) (Math.PI / 180.0D);

        private final ModelPart bone;
        private final ModelPart wind;
        private final ModelPart windCharge;

        Model() {
            this.textureWidth = 64;
            this.textureHeight = 32;
            this.bone = new ModelPart(this);
            this.wind = this.bone.child("wind", new ModelPart(this).pose(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F))
                .box(15, 20, -4.0F, -1.0F, -4.0F, 8, 2, 8)
                .box(0, 9, -3.0F, -2.0F, -3.0F, 6, 4, 6);
            this.windCharge = this.bone.child("wind_charge", new ModelPart(this).pose(0.0F, 0.0F, 0.0F))
                .box(0, 0, -2.0F, -2.0F, -2.0F, 4, 4, 4);
        }

        void render(float age, float scale) {
            this.bone.resetPoseAll();
            this.windCharge.yRot = -age * ROTATION;
            this.wind.yRot = age * ROTATION;
            this.bone.render(scale);
        }
    }
}
