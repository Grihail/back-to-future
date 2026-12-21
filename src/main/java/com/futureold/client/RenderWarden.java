package com.futureold.client;

import java.util.Arrays;
import java.util.HashSet;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityWarden;

/** Warden renderer with its glowing layers: skin, pulsing spots, tendrils and heart. */
final class RenderWarden extends RenderLiving {

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/warden/" + name + ".png");
    }

    private static final ResourceLocation TEXTURE = texture("warden");
    private static final ResourceLocation BIOLUMINESCENT = texture("warden_bioluminescent_layer");
    private static final ResourceLocation HEART = texture("warden_heart");
    private static final ResourceLocation SPOTS_1 = texture("warden_pulsating_spots_1");
    private static final ResourceLocation SPOTS_2 = texture("warden_pulsating_spots_2");

    private final ModelWarden bioluminescent = new ModelWarden(
        new HashSet<>(Arrays.asList("head", "left_arm", "right_arm", "left_leg", "right_leg")));
    private final ModelWarden pulsatingSpots = new ModelWarden(
        new HashSet<>(Arrays.asList("body", "head", "left_arm", "right_arm", "left_leg", "right_leg")));
    private final ModelWarden tendrils = new ModelWarden(
        new HashSet<>(Arrays.asList("left_tendril", "right_tendril")));
    private final ModelWarden heart = new ModelWarden(new HashSet<>(Arrays.asList("body")));

    RenderWarden() {
        super(new ModelWarden(null), 0.9F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }

    @Override
    protected void renderModel(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float ageInTicks,
        float headYaw, float headPitch, float scale) {
        super.renderModel(entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale);
        if (entity.isInvisible()) {
            return;
        }
        EntityWarden warden = (EntityWarden) entity;
        float partial = ageInTicks - entity.ticksExisted;
        float[] args = { limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch, scale };
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.003921569F);
        float lastX = OpenGlHelper.lastBrightnessX;
        float lastY = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        layer(warden, BIOLUMINESCENT, 1.0F, this.bioluminescent, args);
        layer(warden, SPOTS_1, Math.max(0.0F, MathHelper.cos(ageInTicks * 0.045F) * 0.25F), this.pulsatingSpots, args);
        layer(
            warden,
            SPOTS_2,
            Math.max(0.0F, MathHelper.cos(ageInTicks * 0.045F + (float) Math.PI) * 0.25F),
            this.pulsatingSpots,
            args);
        layer(warden, TEXTURE, warden.getTendrilAnimation(partial), this.tendrils, args);
        layer(warden, HEART, warden.getHeartAnimation(partial), this.heart, args);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void layer(EntityWarden warden, ResourceLocation texture, float alpha, ModelWarden model, float[] a) {
        if (alpha <= 0.0F) {
            return;
        }
        bindTexture(texture);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, alpha);
        model.render(warden, a[0], a[1], a[2], a[3], a[4], a[5]);
    }
}
