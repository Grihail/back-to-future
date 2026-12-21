package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.Cows;

/** Cow renderer for vanilla cows: per-variant model and texture, calves with their own. */
public class RenderCow26 extends RenderLiving {

    /** By variant, then the calves'. */
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[Cows.VARIANTS.length * 2];

    static {
        for (int i = 0; i < Cows.VARIANTS.length; i++) {
            TEXTURES[i] = texture(Cows.VARIANTS[i]);
            TEXTURES[i + Cows.VARIANTS.length] = texture(Cows.VARIANTS[i] + "_baby");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/cow/cow_" + name + ".png");
    }

    /** By variant (TemperatureVariants' order: normal, warm, cold). */
    private final ModelCow26[] adults = { new ModelCow26(ModelCow26.Kind.NORMAL), new ModelCow26(ModelCow26.Kind.WARM),
        new ModelCow26(ModelCow26.Kind.COLD) };
    private final ModelCow26 baby = new ModelCow26(ModelCow26.Kind.BABY);

    public RenderCow26() {
        super(new ModelCow26(ModelCow26.Kind.NORMAL), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        EntityCow cow = (EntityCow) entity;
        this.mainModel = cow.isChild() ? this.baby : this.adults[Cows.variant(cow)];
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityCow cow = (EntityCow) entity;
        return TEXTURES[Cows.variant(cow) + (cow.isChild() ? Cows.VARIANTS.length : 0)];
    }
}
