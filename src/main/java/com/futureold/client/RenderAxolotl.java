package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;

import com.futureold.FutureOld;
import com.futureold.entity.EntityAxolotl;

/** Axolotl renderer: adult or baby model with the variant's texture. */
public class RenderAxolotl extends RenderLiving {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[EntityAxolotl.VARIANTS.length * 2];

    static {
        for (int i = 0; i < EntityAxolotl.VARIANTS.length; i++) {
            TEXTURES[i] = texture(EntityAxolotl.VARIANTS[i]);
            TEXTURES[i + EntityAxolotl.VARIANTS.length] = texture(EntityAxolotl.VARIANTS[i] + "_baby");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/axolotl/axolotl_" + name + ".png");
    }

    private final ModelAxolotl adult = new ModelAxolotl(false);
    private final ModelAxolotl baby = new ModelAxolotl(true);

    public RenderAxolotl() {
        super(new ModelAxolotl(false), 0.5F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityAxolotl axolotl = (EntityAxolotl) entity;
        return TEXTURES[axolotl.getVariant() + (axolotl.isChild() ? EntityAxolotl.VARIANTS.length : 0)];
    }
}
