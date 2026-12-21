package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityCamel;
import com.futureold.entity.EntityCamelHusk;

/** Camel and camel husk renderer with their saddle layer. */
public class RenderCamel extends RenderLiving {

    private static final ResourceLocation CAMEL = texture("camel");
    private static final ResourceLocation CAMEL_BABY = texture("camel_baby");
    private static final ResourceLocation CAMEL_HUSK = texture("camel_husk");
    private static final ResourceLocation SADDLE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/equipment/camel_saddle/saddle.png");
    private static final ResourceLocation HUSK_SADDLE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/equipment/camel_husk_saddle/saddle.png");

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/camel/" + name + ".png");
    }

    private final ModelCamel adult = new ModelCamel(ModelCamel.Kind.ADULT);
    private final ModelCamel baby = new ModelCamel(ModelCamel.Kind.BABY);
    private final ModelCamel saddle = new ModelCamel(ModelCamel.Kind.SADDLE);

    public RenderCamel() {
        super(new ModelCamel(ModelCamel.Kind.ADULT), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        boolean baby = entity.isChild() && !(entity instanceof EntityCamelHusk);
        this.mainModel = baby ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        if (entity instanceof EntityCamelHusk) {
            return CAMEL_HUSK;
        }
        return ((EntityLiving) entity).isChild() ? CAMEL_BABY : CAMEL;
    }

    /** The saddle's layer (a grown one's: its model is the adult's). */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntityCamel camel = (EntityCamel) entity;
        if (pass == 0 && camel.isSaddled() && !camel.isChild()) {
            bindTexture(camel instanceof EntityCamelHusk ? HUSK_SADDLE : SADDLE);
            setRenderPassModel(this.saddle);
            return 1;
        }
        return -1;
    }
}
