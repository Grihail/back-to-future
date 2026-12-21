package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityPhantom;

/** Phantom renderer: scaled by size, pitched in flight, with glowing eyes. */
public class RenderPhantom extends RenderLiving {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/phantom/phantom.png");
    private static final ResourceLocation EYES = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/phantom/phantom_eyes.png");

    public RenderPhantom() {
        super(new ModelPhantom(), 0.75F);
        setRenderPassModel(new ModelPhantom());
    }

    @Override
    protected void preRenderCallback(EntityLivingBase entity, float partial) {
        float scale = 1.0F + 0.15F * ((EntityPhantom) entity).getPhantomSize();
        GL11.glScalef(scale, scale, scale);
        GL11.glTranslatef(0.0F, 1.3125F, 0.1875F);
    }

    /** setupRotations: its body's turn, then its pitch. */
    @Override
    protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float bodyYaw, float partial) {
        super.rotateCorpse(entity, ageInTicks, bodyYaw, partial);
        GL11.glRotatef(
            entity.prevRotationPitch + (entity.rotationPitch - entity.prevRotationPitch) * partial,
            1.0F,
            0.0F,
            0.0F);
    }

    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        if (pass != 0) {
            return -1;
        }
        bindTexture(EYES);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
        GL11.glDepthMask(!entity.isInvisible());
        int light = 61680;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        return 1;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
