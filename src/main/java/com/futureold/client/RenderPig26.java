package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.Pigs;
import com.futureold.entity.TemperatureVariants;

/** Pig renderer: the variant's model and texture, and the saddle layer on adults. */
public class RenderPig26 extends RenderLiving {

    /** By variant, then the piglets'. */
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[Pigs.VARIANTS.length * 2];
    private static final ResourceLocation SADDLE = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/equipment/pig_saddle/saddle.png");

    static {
        for (int i = 0; i < Pigs.VARIANTS.length; i++) {
            TEXTURES[i] = texture(Pigs.VARIANTS[i]);
            TEXTURES[i + Pigs.VARIANTS.length] = texture(Pigs.VARIANTS[i] + "_baby");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/pig/pig_" + name + ".png");
    }

    private final ModelPig26 normal = new ModelPig26(ModelPig26.Kind.NORMAL);
    private final ModelPig26 cold = new ModelPig26(ModelPig26.Kind.COLD);
    private final ModelPig26 baby = new ModelPig26(ModelPig26.Kind.BABY);
    private final ModelPig26 saddle = new ModelPig26(ModelPig26.Kind.SADDLE);

    public RenderPig26() {
        super(new ModelPig26(ModelPig26.Kind.NORMAL), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        EntityPig pig = (EntityPig) entity;
        this.mainModel = pig.isChild() ? this.baby : Pigs.variant(pig) == TemperatureVariants.COLD ? this.cold : this.normal;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityPig pig = (EntityPig) entity;
        return TEXTURES[Pigs.variant(pig) + (pig.isChild() ? Pigs.VARIANTS.length : 0)];
    }

    /** The saddle layer: a saddled adult's. */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntityPig pig = (EntityPig) entity;
        if (pass == 0 && pig.getSaddled() && !pig.isChild()) {
            bindTexture(SADDLE);
            setRenderPassModel(this.saddle);
            return 1;
        }
        return -1;
    }
}
