package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityArmadillo;

/** Armadillo renderer: adult or baby model and texture, shadow scaled for babies. */
public class RenderArmadillo extends RenderLiving {

    private static final ResourceLocation ARMADILLO_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/armadillo/armadillo.png");
    private static final ResourceLocation ARMADILLO_BABY_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/armadillo/armadillo_baby.png");

    private final ModelArmadillo adult = new ModelArmadillo(false);
    private final ModelArmadillo baby = new ModelArmadillo(true);

    public RenderArmadillo() {
        super(new ModelArmadillo(false), 0.4F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        // 1.7.10's renderShadow halves a child's shadow itself: undo that half of the age scale
        this.shadowSize = entity.isChild() ? 0.4F * EntityArmadillo.BABY_SCALE * 2.0F : 0.4F;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLivingBase) entity).isChild() ? ARMADILLO_BABY_LOCATION : ARMADILLO_LOCATION;
    }
}
