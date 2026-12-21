package com.futureold.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.entity.Paintings;

/** Draws the mod's paintings from their own texture with back.png behind. */
public final class PaintingRender {

    private static final ResourceLocation BACK = new ResourceLocation("futureold", "textures/painting/back.png");
    private static final Map<String, ResourceLocation> FRONTS = new HashMap<>();
    private static final float EDGE = 0.03125F;
    private static final float BORDER = 0.0625F;

    private PaintingRender() {}

    /** Draws a painting of 26.3's; false for another mod's art (1.7.10 draws it). */
    public static boolean draw(EntityPainting p, double x, double y, double z, float yaw) {
        Paintings.Variant v = Paintings.of(p.art);
        if (v == null) {
            return false;
        }
        ResourceLocation front = FRONTS.get(v.id);
        if (front == null) {
            front = new ResourceLocation("futureold", "textures/painting/" + v.id + ".png");
            FRONTS.put(v.id, front);
        }
        TextureManager textures = Minecraft.getMinecraft()
            .getTextureManager();
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        int w = v.width;
        int h = v.height;
        float offX = -w / 2.0F;
        float offY = -h / 2.0F;
        Tessellator t = Tessellator.instance;
        textures.bindTexture(front);
        for (int sx = 0; sx < w; sx++) {
            for (int sy = 0; sy < h; sy++) {
                float x0 = offX + sx + 1;
                float x1 = offX + sx;
                float y0 = offY + sy + 1;
                float y1 = offY + sy;
                light(p, (x0 + x1) / 2.0F, (y0 + y1) / 2.0F);
                float u0 = (float) (w - sx) / w;
                float u1 = (float) (w - (sx + 1)) / w;
                float v0 = (float) (h - sy) / h;
                float v1 = (float) (h - (sy + 1)) / h;
                t.startDrawingQuads();
                t.setNormal(0.0F, 0.0F, -1.0F);
                t.addVertexWithUV(x0, y1, -EDGE, u1, v0);
                t.addVertexWithUV(x1, y1, -EDGE, u0, v0);
                t.addVertexWithUV(x1, y0, -EDGE, u0, v1);
                t.addVertexWithUV(x0, y0, -EDGE, u1, v1);
                t.draw();
            }
        }
        textures.bindTexture(BACK);
        for (int sx = 0; sx < w; sx++) {
            for (int sy = 0; sy < h; sy++) {
                float x0 = offX + sx + 1;
                float x1 = offX + sx;
                float y0 = offY + sy + 1;
                float y1 = offY + sy;
                light(p, (x0 + x1) / 2.0F, (y0 + y1) / 2.0F);
                t.startDrawingQuads();
                t.setNormal(0.0F, 0.0F, 1.0F);
                t.addVertexWithUV(x0, y0, EDGE, 1.0D, 0.0D);
                t.addVertexWithUV(x1, y0, EDGE, 0.0D, 0.0D);
                t.addVertexWithUV(x1, y1, EDGE, 0.0D, 1.0D);
                t.addVertexWithUV(x0, y1, EDGE, 1.0D, 1.0D);
                if (sy == h - 1) {
                    t.setNormal(0.0F, 1.0F, 0.0F);
                    t.addVertexWithUV(x0, y0, -EDGE, 0.0D, 0.0D);
                    t.addVertexWithUV(x1, y0, -EDGE, 1.0D, 0.0D);
                    t.addVertexWithUV(x1, y0, EDGE, 1.0D, BORDER);
                    t.addVertexWithUV(x0, y0, EDGE, 0.0D, BORDER);
                }
                if (sy == 0) {
                    t.setNormal(0.0F, -1.0F, 0.0F);
                    t.addVertexWithUV(x0, y1, EDGE, 0.0D, 0.0D);
                    t.addVertexWithUV(x1, y1, EDGE, 1.0D, 0.0D);
                    t.addVertexWithUV(x1, y1, -EDGE, 1.0D, BORDER);
                    t.addVertexWithUV(x0, y1, -EDGE, 0.0D, BORDER);
                }
                if (sx == w - 1) {
                    t.setNormal(-1.0F, 0.0F, 0.0F);
                    t.addVertexWithUV(x0, y0, EDGE, BORDER, 0.0D);
                    t.addVertexWithUV(x0, y1, EDGE, BORDER, 1.0D);
                    t.addVertexWithUV(x0, y1, -EDGE, 0.0D, 1.0D);
                    t.addVertexWithUV(x0, y0, -EDGE, 0.0D, 0.0D);
                }
                if (sx == 0) {
                    t.setNormal(1.0F, 0.0F, 0.0F);
                    t.addVertexWithUV(x1, y0, -EDGE, BORDER, 0.0D);
                    t.addVertexWithUV(x1, y1, -EDGE, BORDER, 1.0D);
                    t.addVertexWithUV(x1, y1, EDGE, 0.0D, 1.0D);
                    t.addVertexWithUV(x1, y0, EDGE, 0.0D, 0.0D);
                }
                t.draw();
            }
        }
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glPopMatrix();
        return true;
    }

    /** 1.7.10's RenderPainting.func_77008_a: the light of the block a part of the painting is at (in blocks). */
    private static void light(EntityPainting p, float cx, float cy) {
        int i = MathHelper.floor_double(p.posX);
        int j = MathHelper.floor_double(p.posY + cy);
        int k = MathHelper.floor_double(p.posZ);
        if (p.hangingDirection == 2) {
            i = MathHelper.floor_double(p.posX + cx);
        }
        if (p.hangingDirection == 1) {
            k = MathHelper.floor_double(p.posZ - cx);
        }
        if (p.hangingDirection == 0) {
            i = MathHelper.floor_double(p.posX - cx);
        }
        if (p.hangingDirection == 3) {
            k = MathHelper.floor_double(p.posZ + cx);
        }
        int light = p.worldObj.getLightBrightnessForSkyBlocks(i, j, k, 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light % 65536, light / 65536);
        GL11.glColor3f(1.0F, 1.0F, 1.0F);
    }
}
