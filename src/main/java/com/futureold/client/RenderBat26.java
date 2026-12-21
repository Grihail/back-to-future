package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;

/** 26.3 bat renderer using ModelBat26 at its own size, without 1.7.10's scaling and offsets. */
public class RenderBat26 extends RenderLiving {

    private static final ResourceLocation TEXTURE = new ResourceLocation(FutureOld.MOD_ID,
        "textures/entity/bat/bat.png");

    public RenderBat26() {
        super(new ModelBat26(), 0.25F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
