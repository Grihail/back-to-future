package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.Chickens;
import com.futureold.entity.TemperatureVariants;

/** Chicken renderer with 26.3's per-variant models and textures. */
public class RenderChicken extends RenderLiving {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[Chickens.VARIANTS.length * 2];

    static {
        for (int i = 0; i < Chickens.VARIANTS.length; i++) {
            TEXTURES[i] = texture(Chickens.VARIANTS[i]);
            TEXTURES[i + Chickens.VARIANTS.length] = texture(Chickens.VARIANTS[i] + "_baby");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/chicken/chicken_" + name + ".png");
    }

    private final ModelChicken normal = new ModelChicken(ModelChicken.Kind.NORMAL);
    private final ModelChicken cold = new ModelChicken(ModelChicken.Kind.COLD);
    private final ModelChicken baby = new ModelChicken(ModelChicken.Kind.BABY);

    public RenderChicken() {
        super(new ModelChicken(ModelChicken.Kind.NORMAL), 0.3F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        EntityChicken chicken = (EntityChicken) entity;
        this.mainModel = chicken.isChild() ? this.baby
            : Chickens.variant(chicken) == TemperatureVariants.COLD ? this.cold : this.normal;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    /** extractRenderState's flap and flapSpeed, as the wings' angle (ChickenModel.setupAnim). */
    @Override
    protected float handleRotationFloat(EntityLivingBase entity, float partial) {
        EntityChicken c = (EntityChicken) entity;
        float flap = c.field_70888_h + (c.field_70886_e - c.field_70888_h) * partial;
        float flapSpeed = c.field_70884_g + (c.destPos - c.field_70884_g) * partial;
        return (MathHelper.sin(flap) + 1.0F) * flapSpeed;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityChicken c = (EntityChicken) entity;
        return TEXTURES[Chickens.variant(c) + (c.isChild() ? Chickens.VARIANTS.length : 0)];
    }
}
