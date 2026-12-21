package com.futureold.client;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockBanner;
import com.futureold.entity.EntityCat;

/** Cat renderer: model, coat, lying pose and collar. */
public class RenderCat extends RenderLiving {

    private static final ResourceLocation[] TEXTURES = new ResourceLocation[EntityCat.VARIANTS.length * 2];

    static {
        for (int i = 0; i < EntityCat.VARIANTS.length; i++) {
            String path = "textures/entity/cat/cat_" + EntityCat.VARIANTS[i];
            TEXTURES[i] = new ResourceLocation(FutureOld.MOD_ID, path + ".png");
            TEXTURES[i + EntityCat.VARIANTS.length] = new ResourceLocation(FutureOld.MOD_ID, path + "_baby.png");
        }
    }

    private static final ResourceLocation COLLAR = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/cat/cat_collar.png");
    private static final ResourceLocation COLLAR_BABY = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/entity/cat/cat_collar_baby.png");

    private final ModelCat adult = new ModelCat(false, false);
    private final ModelCat baby = new ModelCat(true, false);
    private final ModelCat adultCollar = new ModelCat(false, true);
    private final ModelCat babyCollar = new ModelCat(true, true);

    public RenderCat() {
        super(new ModelCat(false, false), 0.4F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        ModelCat model = entity.isChild() ? this.baby : this.adult;
        model.partial = partial;
        this.adultCollar.partial = partial;
        this.babyCollar.partial = partial;
        this.mainModel = model;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityCat cat = (EntityCat) entity;
        return TEXTURES[cat.getVariant() + (cat.isChild() ? EntityCat.VARIANTS.length : 0)];
    }

    /** setupRotations: a lying cat moves over and turns 90 degrees about its length. */
    @Override
    protected void rotateCorpse(EntityLivingBase entity, float ageInTicks, float bodyYaw, float partial) {
        super.rotateCorpse(entity, ageInTicks, bodyYaw, partial);
        EntityCat cat = (EntityCat) entity;
        float lieDownAmount = cat.getLieDownAmount(partial);
        if (lieDownAmount > 0.0F) {
            GL11.glTranslatef(0.4F * lieDownAmount, 0.15F * lieDownAmount, 0.1F * lieDownAmount);
            GL11.glRotatef(lieDownAmount * 90.0F, 0.0F, 0.0F, 1.0F);
            if (cat.isLyingOnTopOfSleepingPlayer()) {
                GL11.glTranslatef(0.15F * lieDownAmount, 0.0F, 0.0F);
            }
        }
    }

    /** The collar pass: tame cats only, tinted (DyeColor's texture color). */
    @Override
    protected int shouldRenderPass(EntityLivingBase entity, int pass, float partial) {
        EntityCat cat = (EntityCat) entity;
        if (pass == 0 && cat.isTamed() && !cat.isInvisible()) {
            bindTexture(cat.isChild() ? COLLAR_BABY : COLLAR);
            int color = BlockBanner.COLORS[cat.getCollarColor()];
            GL11.glColor3f((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
            setRenderPassModel(cat.isChild() ? this.babyCollar : this.adultCollar);
            return 1;
        }
        if (pass == 1) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        return -1;
    }
}
