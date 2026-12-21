package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntitySquid;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.EntityGlowSquid;

/** Squid and glow squid renderer, adult and baby. */
public class RenderSquid extends RenderLiving {

    private static final ResourceLocation SQUID = texture("squid");
    private static final ResourceLocation SQUID_BABY = texture("squid_baby");
    private static final ResourceLocation GLOW_SQUID = texture("glow_squid");
    private static final ResourceLocation GLOW_SQUID_BABY = texture("glow_squid_baby");

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/squid/" + name + ".png");
    }

    private final ModelSquid adult = new ModelSquid(false);
    private final ModelSquid baby = new ModelSquid(true);

    public RenderSquid() {
        super(new ModelSquid(false), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        boolean child = entity.isChild();
        this.mainModel = child ? this.baby : this.adult;
        this.shadowSize = child ? 0.35F : 0.7F;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float bodyRot, float partial) {
        EntitySquid s = (EntitySquid) entity;
        boolean child = s.isChild();
        float xBodyRot = s.prevSquidPitch + (s.squidPitch - s.prevSquidPitch) * partial;
        float zBodyRot = s.prevSquidYaw + (s.squidYaw - s.prevSquidYaw) * partial;
        GL11.glTranslatef(0.0F, child ? 0.25F : 0.5F, 0.0F);
        GL11.glRotatef(180.0F - bodyRot, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(xBodyRot, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(zBodyRot, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(0.0F, child ? -0.6F : -1.2F, 0.0F);
    }

    /** extractRenderState's tentacleAngle. */
    @Override
    protected float handleRotationFloat(EntityLivingBase entity, float partial) {
        EntitySquid s = (EntitySquid) entity;
        return s.lastTentacleAngle + (s.tentacleAngle - s.lastTentacleAngle) * partial;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        boolean child = ((EntitySquid) entity).isChild();
        if (entity instanceof EntityGlowSquid) {
            return child ? GLOW_SQUID_BABY : GLOW_SQUID;
        }
        return child ? SQUID_BABY : SQUID;
    }
}
