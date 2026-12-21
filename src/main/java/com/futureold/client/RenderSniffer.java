package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;

/** Sniffer renderer; never frustum-culled since its head reaches out of its box. */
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
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLivingBase) entity).isChild() ? SNIFFLET_LOCATION : SNIFFER_LOCATION;
    }
}
