package com.futureold.client;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemPotion;
import net.minecraft.potion.PotionHelper;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;
import com.futureold.entity.EntityLingeringPotion;

/** Renderers for the thrown lingering potion, its cloud and the dragon's fireball. */
final class RenderPotions {

    private RenderPotions() {}

    /** A sprite facing the camera, half a block (RenderSnowball.func_77026_a). */
    private static void face(Tessellator t, float u0, float u1, float v0, float v1) {
        t.startDrawingQuads();
        t.setNormal(0.0F, 1.0F, 0.0F);
        t.addVertexWithUV(-0.5D, -0.25D, 0.0D, u0, v1);
        t.addVertexWithUV(0.5D, -0.25D, 0.0D, u1, v1);
        t.addVertexWithUV(0.5D, 0.75D, 0.0D, u1, v0);
        t.addVertexWithUV(-0.5D, 0.75D, 0.0D, u0, v0);
        t.draw();
    }

    static final class Lingering extends Render {

        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
            EntityLingeringPotion potion = (EntityLingeringPotion) entity;
            IIcon bottle = potion.stack()
                .getIconIndex();
            if (bottle == null) {
                return;
            }
            GL11.glPushMatrix();
            GL11.glTranslatef((float) x, (float) y, (float) z);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            bindEntityTexture(entity);
            GL11.glRotatef(180.0F - this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
            int c = PotionHelper.func_77915_a(potion.getPotionDamage(), false);
            GL11.glColor3f((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F);
            IIcon overlay = ItemPotion.func_94589_d("overlay");
            Tessellator t = Tessellator.instance;
            face(t, overlay.getMinU(), overlay.getMaxU(), overlay.getMinV(), overlay.getMaxV());
            GL11.glColor3f(1.0F, 1.0F, 1.0F);
            face(t, bottle.getMinU(), bottle.getMaxU(), bottle.getMinV(), bottle.getMaxV());
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glPopMatrix();
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            return TextureMap.locationItemsTexture;
        }
    }

    static final class Cloud extends Render {

        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {}

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }
    }

    static final class Fireball extends Render {

        private static final ResourceLocation TEXTURE = new ResourceLocation(
            FutureOld.MOD_ID,
            "textures/entity/dragon_fireball.png");

        @Override
        public void doRender(Entity entity, double x, double y, double z, float yaw, float partial) {
            GL11.glPushMatrix();
            bindEntityTexture(entity);
            GL11.glTranslatef((float) x, (float) y, (float) z);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glScalef(2.0F, 2.0F, 2.0F);
            GL11.glRotatef(180.0F - this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            face(Tessellator.instance, 0.0F, 1.0F, 0.0F, 1.0F);
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glPopMatrix();
        }

        @Override
        protected ResourceLocation getEntityTexture(Entity entity) {
            return TEXTURE;
        }
    }

}
