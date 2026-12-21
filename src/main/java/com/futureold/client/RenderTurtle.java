package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityTurtle;

/** Turtle renderer: adult or baby model and texture, shadow by age. */
public class RenderTurtle extends RenderLiving {

    private static final ResourceLocation TURTLE_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/turtle/turtle.png");
    private static final ResourceLocation BABY_TURTLE_LOCATION = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/turtle/turtle_baby.png");

    private final ModelTurtle adult = new ModelTurtle(false);
    private final ModelTurtle baby = new ModelTurtle(true);

    public RenderTurtle() {
        super(new ModelTurtle(false), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        // 1.7.10's renderShadow halves a child's shadow itself: undo that half of the age scale
        this.shadowSize = entity.isChild() ? 0.7F * EntityTurtle.BABY_SCALE * 0.83F * 2.0F : 0.7F;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return ((EntityLivingBase) entity).isChild() ? BABY_TURTLE_LOCATION : TURTLE_LOCATION;
    }
}
