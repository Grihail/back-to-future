package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;

/**
 * 26.3's SnifferRenderer: the adult or the snifflet's model (AgeableMobRenderer), sniffer.png or snifflet.png;
 * shadow 1.1, times the baby's age scale of 0.5 (MobRenderer.getShadowRadius).
 * <p>
 * 26.3 culls it by its box grown 0.6 (its head reaches out of it): 1.7.10 culls by the box itself, so it is never
 * culled (ignoreFrustumCheck, set by the entity on the client).
 */
public class RenderSniffer extends RenderLiving {

    private static final ResourceLocation SNIFFER_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/sniffer/sniffer.png");
    private static final ResourceLocation SNIFFLET_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/sniffer/snifflet.png");

    private final ModelSniffer adult = new ModelSniffer(false);
    private final ModelSniffer baby = new ModelSniffer(true);

    public RenderSniffer() {
        super(new ModelSniffer(false), 1.1F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        this.shadowSize = entity.isChild() ? 1.1F * 0.5F : 1.1F;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLivingBase) entity).isChild() ? SNIFFLET_LOCATION : SNIFFER_LOCATION;
    }
}
