package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityRabbit;

/** Rabbit renderer: adult or baby model and its coat texture. */
public class RenderRabbit extends RenderLiving {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[EntityRabbit.VARIANTS.length * 2];
    private static final ResourceLocation EVIL = texture("caerbannog");
    private static final ResourceLocation EVIL_BABY = texture("caerbannog_baby");
    private static final ResourceLocation TOAST = texture("toast");
    private static final ResourceLocation TOAST_BABY = texture("toast_baby");

    static {
        for (int i = 0; i < EntityRabbit.VARIANTS.length; i++) {
            TEXTURES[i] = texture(EntityRabbit.VARIANTS[i]);
            TEXTURES[i + EntityRabbit.VARIANTS.length] = texture(EntityRabbit.VARIANTS[i] + "_baby");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/rabbit/rabbit_" + name + ".png");
    }

    private final ModelRabbit adult = new ModelRabbit(false);
    private final ModelRabbit baby = new ModelRabbit(true);

    public RenderRabbit() {
        super(new ModelRabbit(false), 0.3F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityRabbit rabbit = (EntityRabbit) entity;
        boolean isBaby = rabbit.isChild();
        if (rabbit.isToast()) {
            return isBaby ? TOAST_BABY : TOAST;
        }
        if (rabbit.getVariant() == EntityRabbit.EVIL) {
            return isBaby ? EVIL_BABY : EVIL;
        }
        return TEXTURES[rabbit.getVariant() + (isBaby ? EntityRabbit.VARIANTS.length : 0)];
    }
}
