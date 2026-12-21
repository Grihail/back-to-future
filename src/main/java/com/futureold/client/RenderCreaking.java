package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityCreaking;

/** Creaking renderer with glowing eyes while awake. */
final class RenderCreaking extends RenderLiving {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/creaking/creaking.png");
    private static final ResourceLocation EYES = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/creaking/creaking_eyes.png");

    RenderCreaking() {
        super(new ModelCreaking(false), 0.6F);
        setRenderPassModel(new ModelCreaking(true));
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }

    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        if (pass != 0) {
            return -1;
        }
        EntityCreaking creaking = (EntityCreaking) entity;
        boolean eyesGlowing = creaking.isTearingDown() ? creaking.hasGlowingEyes() : creaking.isActive();
        if (!eyesGlowing) {
            return -1;
        }
        bindTexture(EYES);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
        GL11.glDepthMask(false);
        int light = 61680;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        return 1;
    }
}
