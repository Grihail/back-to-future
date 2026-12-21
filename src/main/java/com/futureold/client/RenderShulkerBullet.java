package com.futureold.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

/** Shulker bullet: three crossed spinning plates inside a faint glow. */
public class RenderShulkerBullet extends Render {

    private static final ResourceLocation TEXTURE = ContainerRenders.texture("entity/shulker/spark");
    /** The glow's color, 654311423: white at 0x26 alpha. */
    private static final float GLOW_ALPHA = 0x26 / 255.0F;

    private final Model model = new Model();

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        GL11.glPushMatrix();
        float tc = entity.ticksExisted + partial;
        GL11.glTranslatef((float) x, (float) y + 0.15F, (float) z);
        GL11.glRotatef(MathHelper.sin(tc * 0.1F) * 180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(MathHelper.cos(tc * 0.1F) * 180.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(MathHelper.sin(tc * 0.15F) * 360.0F, 0.0F, 0.0F, 1.0F);
        GL11.glScalef(-0.5F, -0.5F, 0.5F);
        bindEntityTexture(entity);
        // getBlockLightLevel 15
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        this.model.main.rotateAngleY = (entity.prevRotationYaw
            + (entity.rotationYaw - entity.prevRotationYaw) * partial) * (float) (Math.PI / 180.0D);
        this.model.main.rotateAngleX = (entity.prevRotationPitch
            + (entity.rotationPitch - entity.prevRotationPitch) * partial) * (float) (Math.PI / 180.0D);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.model.main.render(0.0625F);
        GL11.glScalef(1.5F, 1.5F, 1.5F);
        // entityTranslucent: blended, both sides
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, GLOW_ALPHA);
        this.model.main.render(0.0625F);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }

    /** ShulkerBulletModel: three plates (8 x 8 x 2, each way) on 64 x 32. */
    private static final class Model extends ModelBase {

        final ModelRenderer main;

        Model() {
            this.textureWidth = 64;
            this.textureHeight = 32;
            this.main = new ModelRenderer(this);
            this.main.setTextureOffset(0, 0)
                .addBox(-4.0F, -4.0F, -1.0F, 8, 8, 2);
            this.main.setTextureOffset(0, 10)
                .addBox(-1.0F, -4.0F, -4.0F, 2, 8, 8);
            this.main.setTextureOffset(20, 0)
                .addBox(-4.0F, -1.0F, -4.0F, 8, 2, 8);
        }
    }
}
