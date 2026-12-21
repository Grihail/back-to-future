package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;

/** Goat renderer: adult or baby model and texture, smaller shadow for a baby. */
public class RenderGoat extends RenderLiving {

    private static final ResourceLocation GOAT_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/goat/goat.png");
    private static final ResourceLocation BABY_GOAT_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/goat/goat_baby.png");
    private static final float BABY_SCALE = 0.55F;

    private final ModelGoat adult = new ModelGoat(false);
    private final ModelGoat baby = new ModelGoat(true);

    public RenderGoat() {
        super(new ModelGoat(false), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        // 1.7.10's renderShadow halves a child's shadow itself: undo that half of the age scale
        this.shadowSize = entity.isChild() ? 0.7F * BABY_SCALE * 2.0F : 0.7F;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLivingBase) entity).isChild() ? BABY_GOAT_LOCATION : GOAT_LOCATION;
    }
}
