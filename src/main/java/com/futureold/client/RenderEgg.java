package com.futureold.client;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.entity.Chickens;

/** Thrown egg drawn with the sprite of its egg variant. */
public class RenderEgg extends Render {

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
        ItemStack item = Chickens.egg(Chickens.eggVariant((EntityEgg) entity));
        IIcon icon = item.getItem()
            .getIconFromDamage(item.getItemDamage());
        if (icon == null) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glScalef(0.5F, 0.5F, 0.5F);
        bindEntityTexture(entity);
        Tessellator t = Tessellator.instance;
        float u0 = icon.getMinU();
        float u1 = icon.getMaxU();
        float v0 = icon.getMinV();
        float v1 = icon.getMaxV();
        GL11.glRotatef(180.0F - this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        t.startDrawingQuads();
        t.setNormal(0.0F, 1.0F, 0.0F);
        t.addVertexWithUV(-0.5D, -0.25D, 0.0D, u0, v1);
        t.addVertexWithUV(0.5D, -0.25D, 0.0D, u1, v1);
        t.addVertexWithUV(0.5D, 0.75D, 0.0D, u1, v0);
        t.addVertexWithUV(-0.5D, 0.75D, 0.0D, u0, v0);
        t.draw();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationItemsTexture;
    }
}
