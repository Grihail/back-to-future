package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;

/** Ocelot renderer with the adult or kitten model. */
public class RenderOcelot26 extends RenderLiving {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/cat/ocelot.png");
    private static final ResourceLocation BABY_TEXTURE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/cat/ocelot_baby.png");

    private final ModelCat adult = new ModelCat(false, false, true);
    private final ModelCat baby = new ModelCat(true, false, true);

    public RenderOcelot26() {
        super(new ModelCat(false, false, true), 0.4F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        ModelCat model = entity.isChild() ? this.baby : this.adult;
        model.partial = partial;
        this.mainModel = model;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLiving) entity).isChild() ? BABY_TEXTURE : TEXTURE;
    }
}
