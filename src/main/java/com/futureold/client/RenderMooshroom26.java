package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.entity.Mooshrooms;

/** Mooshroom with 26.3 cow models and mushrooms on its back and head. */
public class RenderMooshroom26 extends RenderLiving {

    /** By variant, then the calves'. */
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[Mooshrooms.VARIANTS.length * 2];

    static {
        for (int i = 0; i < Mooshrooms.VARIANTS.length; i++) {
            TEXTURES[i] = texture(Mooshrooms.VARIANTS[i]);
            TEXTURES[i + Mooshrooms.VARIANTS.length] = texture(Mooshrooms.VARIANTS[i] + "_baby");
        }
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/entity/cow/mooshroom_" + name + ".png");
    }

    private final ModelCow26 adult = new ModelCow26(ModelCow26.Kind.NORMAL);
    private final ModelCow26 baby = new ModelCow26(ModelCow26.Kind.BABY);

    public RenderMooshroom26() {
        super(new ModelCow26(ModelCow26.Kind.NORMAL), 0.7F);
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partial) {
        this.mainModel = entity.isChild() ? this.baby : this.adult;
        super.doRender(entity, x, y, z, yaw, partial);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        EntityMooshroom m = (EntityMooshroom) entity;
        return TEXTURES[Mooshrooms.variant(m) + (m.isChild() ? Mooshrooms.VARIANTS.length : 0)];
    }

    /** MushroomCowMushroomLayer.submit. */
    @Override
    protected void renderEquippedItems(EntityLivingBase entity, float partial) {
        super.renderEquippedItems(entity, partial);
        if (entity.isChild() || entity.isInvisible()) {
            return;
        }
        Block mushroom = Mooshrooms.variant((EntityMooshroom) entity) == Mooshrooms.BROWN ? Blocks.brown_mushroom
            : Blocks.red_mushroom;
        bindTexture(TextureMap.locationBlocksTexture);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPushMatrix();
        GL11.glTranslatef(0.2F, -0.35F, 0.5F);
        GL11.glRotatef(-48.0F, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        this.field_147909_c.renderBlockAsItem(mushroom, 0, 1.0F);
        GL11.glPopMatrix();
        GL11.glPushMatrix();
        GL11.glTranslatef(0.2F, -0.35F, 0.5F);
        GL11.glRotatef(42.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(0.1F, 0.0F, -0.6F);
        GL11.glRotatef(-48.0F, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        this.field_147909_c.renderBlockAsItem(mushroom, 0, 1.0F);
        GL11.glPopMatrix();
        GL11.glPushMatrix();
        this.adult.head.translateAndRotate(0.0625F);
        GL11.glTranslatef(0.0F, -0.7F, -0.2F);
        GL11.glRotatef(-78.0F, 0.0F, 1.0F, 0.0F);
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        this.field_147909_c.renderBlockAsItem(mushroom, 0, 1.0F);
        GL11.glPopMatrix();
        GL11.glDisable(GL11.GL_CULL_FACE);
    }
}
