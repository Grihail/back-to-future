package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityGuardian;

/** Guardian and elder guardian renderer with the beam to their target. */
public class RenderGuardian extends RenderLiving {

    private static final ResourceLocation GUARDIAN_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/guardian/guardian.png");
    public static final ResourceLocation GUARDIAN_ELDER_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/guardian/guardian_elder.png");
    private static final ResourceLocation GUARDIAN_BEAM_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/guardian/guardian_beam.png");

    private final boolean elder;

    public RenderGuardian(boolean elder) {
        super(new ModelGuardian(elder), elder ? 1.2F : 0.5F);
        this.elder = elder;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return this.elder ? GUARDIAN_ELDER_LOCATION : GUARDIAN_LOCATION;
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        super.doRender(entity, x, y, z, yaw, partial);
        EntityGuardian guardian = (EntityGuardian) entity;
        EntityLivingBase target = guardian.getActiveAttackTarget();
        if (target == null) {
            return;
        }
        float attackScale = guardian.getAttackAnimationScale(partial);
        float attackTime = guardian.getClientSideAttackTime() + partial;
        // getPosition(target, bbHeight * 0.5) less the eyes
        Vec3 eyes = ModelGuardian.eyePosition(guardian, partial);
        double tx = target.lastTickPosX + (target.posX - target.lastTickPosX) * partial;
        double ty = target.lastTickPosY + (target.posY - target.lastTickPosY) * partial
            - target.yOffset
            + target.height * 0.5D;
        double tz = target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * partial;
        float texVOff = attackTime * 0.5F % 1.0F;
        GL11.glPushMatrix();
        GL11.glTranslated(x, y + guardian.getEyeHeight(), z);
        renderBeam(tx - eyes.xCoord, ty - eyes.yCoord, tz - eyes.zCoord, attackTime, attackScale, texVOff);
        GL11.glPopMatrix();
    }

    private void renderBeam(double bx, double by, double bz, float timeInTicks, float scale, float texVOff) {
        double len = Math.sqrt(bx * bx + by * by + bz * bz);
        float length = (float) (len + 1.0D);
        bx /= len;
        by /= len;
        bz /= len;
        float xRot = (float) Math.acos(by);
        float yRot = (float) (Math.PI / 2.0D) - (float) Math.atan2(bz, bx);
        GL11.glRotatef(yRot * (180.0F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(xRot * (180.0F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
        float rot = timeInTicks * 0.05F * -1.5F;
        float colorScale = scale * scale;
        int red = 64 + (int) (colorScale * 191.0F);
        int green = 32 + (int) (colorScale * 191.0F);
        int blue = 128 - (int) (colorScale * 64.0F);
        float wnx = MathHelper.cos(rot + (float) (Math.PI * 3.0D / 4.0D)) * 0.282F;
        float wnz = MathHelper.sin(rot + (float) (Math.PI * 3.0D / 4.0D)) * 0.282F;
        float enx = MathHelper.cos(rot + (float) (Math.PI / 4.0D)) * 0.282F;
        float enz = MathHelper.sin(rot + (float) (Math.PI / 4.0D)) * 0.282F;
        float wsx = MathHelper.cos(rot + (float) Math.PI * 5.0F / 4.0F) * 0.282F;
        float wsz = MathHelper.sin(rot + (float) Math.PI * 5.0F / 4.0F) * 0.282F;
        float esx = MathHelper.cos(rot + (float) Math.PI * 7.0F / 4.0F) * 0.282F;
        float esz = MathHelper.sin(rot + (float) Math.PI * 7.0F / 4.0F) * 0.282F;
        float wx = MathHelper.cos(rot + (float) Math.PI) * 0.2F;
        float wz = MathHelper.sin(rot + (float) Math.PI) * 0.2F;
        float ex = MathHelper.cos(rot + 0.0F) * 0.2F;
        float ez = MathHelper.sin(rot + 0.0F) * 0.2F;
        float nx = MathHelper.cos(rot + (float) (Math.PI / 2.0D)) * 0.2F;
        float nz = MathHelper.sin(rot + (float) (Math.PI / 2.0D)) * 0.2F;
        float sx = MathHelper.cos(rot + (float) (Math.PI * 3.0D / 2.0D)) * 0.2F;
        float sz = MathHelper.sin(rot + (float) (Math.PI * 3.0D / 2.0D)) * 0.2F;
        float top = length;
        float minV = -1.0F + texVOff;
        float maxV = minV + length * 2.5F;
        float vBase = MathHelper.floor_float(timeInTicks) % 2 == 0 ? 0.5F : 0.0F;

        // entityCutout: culled, alpha cut at 0.1, no blending; full bright
        bindTexture(GUARDIAN_BEAM_LOCATION);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDepthMask(true);
        float lx = OpenGlHelper.lastBrightnessX;
        float ly = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA(red, green, blue, 255);
        t.addVertexWithUV(wx, top, wz, 0.4999D, maxV);
        t.addVertexWithUV(wx, 0.0D, wz, 0.4999D, minV);
        t.addVertexWithUV(ex, 0.0D, ez, 0.0D, minV);
        t.addVertexWithUV(ex, top, ez, 0.0D, maxV);
        t.addVertexWithUV(nx, top, nz, 0.4999D, maxV);
        t.addVertexWithUV(nx, 0.0D, nz, 0.4999D, minV);
        t.addVertexWithUV(sx, 0.0D, sz, 0.0D, minV);
        t.addVertexWithUV(sx, top, sz, 0.0D, maxV);
        t.addVertexWithUV(wnx, top, wnz, 0.5D, vBase + 0.5F);
        t.addVertexWithUV(enx, top, enz, 1.0D, vBase + 0.5F);
        t.addVertexWithUV(esx, top, esz, 1.0D, vBase);
        t.addVertexWithUV(wsx, top, wsz, 0.5D, vBase);
        t.draw();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
        GL11.glEnable(GL11.GL_LIGHTING);
    }
}
