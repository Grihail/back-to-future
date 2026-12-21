package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

/** Breeze renderer: translucent body with the wind and eye layers, visible even when invisible. */
final class RenderBreeze extends RenderLiving {

    private static final ResourceLocation TEXTURE = texture("breeze");
    private static final ResourceLocation WIND = texture("breeze_wind");
    private static final ResourceLocation EYES = texture("breeze_eyes");

    private final ModelBreeze wind = new ModelBreeze(ModelBreeze.Layer.WIND);
    private final ModelBreeze eyes = new ModelBreeze(ModelBreeze.Layer.EYES);

    RenderBreeze() {
        super(new ModelBreeze(ModelBreeze.Layer.BODY), 0.5F);
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/breeze/" + name + ".png");
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }

    /** entityTranslucent: blended, both sides drawn. */
    @Override
    protected void renderModel(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float ageInTicks,
        float headYaw, float headPitch, float scale) {
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        super.renderModel(entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
    }

    /** Pass 0 the wind, 1 the eyes, 2 puts back what they changed. */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        switch (pass) {
            case 0: {
                setRenderPassModel(this.wind);
                bindTexture(WIND);
                float offset = (entity.ticksExisted + partial) * 0.02F % 1.0F;
                GL11.glMatrixMode(GL11.GL_TEXTURE);
                GL11.glLoadIdentity();
                GL11.glTranslatef(offset, 0.0F, 0.0F);
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                return 1;
            }
            case 1: {
                GL11.glMatrixMode(GL11.GL_TEXTURE);
                GL11.glLoadIdentity();
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                GL11.glEnable(GL11.GL_LIGHTING);
                setRenderPassModel(this.eyes);
                bindTexture(EYES);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                GL11.glDepthMask(false);
                int light = 15 << 20 | 15 << 4;
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                return 1;
            }
            case 2: {
                GL11.glDepthMask(true);
                int light = entity.getBrightnessForRender(partial);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
                return -1;
            }
            default:
                return -1;
        }
    }

    /** The layers are not reddened when it is hurt (OverlayTexture.NO_OVERLAY). */
    @Override
    protected int inheritRenderPass(EntityLivingBase entity, int pass, float partial) {
        return -1;
    }
}
