package com.futureold.client.advancement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;

/** The bits of 26.3's GuiGraphics the advancement screens use: sprites, nine-slice, lines, fills, items, scissor. */
final class GuiDraw {

    private static final RenderItem ITEMS = new RenderItem();

    private GuiDraw() {}

    static ResourceLocation texture(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/gui/advancements/" + name + ".png");
    }

    private static void bind(String name) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture(name));
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
    }

    /** blitSprite of a stretched sprite: the whole texture at its size (w by h). */
    static void sprite(String name, int x, int y, int w, int h) {
        bind(name);
        Gui.func_146110_a(x, y, 0, 0, w, h, w, h);
    }

    /** blit: part of a texture of texW by texH. */
    static void blit(String name, int x, int y, int u, int v, int w, int h, int texW, int texH) {
        bind(name);
        Gui.func_146110_a(x, y, u, v, w, h, texW, texH);
    }

    /** blitSprite of a nine-slice sprite (200 by 26, border 10) at w by h. */
    static void nineSlice(String name, int x, int y, int w, int h) {
        nineSlice(name, x, y, w, h, x, y, x + w, y + h);
    }

    /** Draws part of a nine-slice sprite: the sprite at sw by sh, moved by -u, -v and cut to x, y, w, h. */
    static void nineSlicePart(String name, int sw, int sh, int u, int v, int x, int y, int w, int h) {
        nineSlice(name, x - u, y - v, sw, sh, x, y, x + w, y + h);
    }

    private static void nineSlice(String name, int x, int y, int w, int h, int cx0, int cy0, int cx1, int cy1) {
        bind(name);
        final int tw = 200, th = 26, b = 10;
        int left = Math.min(b, w / 2), right = Math.min(b, w - left);
        int top = Math.min(b, h / 2), bottom = Math.min(b, h - top);
        int midW = w - left - right, midH = h - top - bottom;
        int[] cols = { 0, left, tw - right };
        int[] colW = { left, tw - 2 * b, right };
        int[] dx = { x, x + left, x + w - right };
        int[] dw = { left, midW, right };
        int[] rows = { 0, top, th - bottom };
        int[] rowH = { top, th - 2 * b, bottom };
        int[] dy = { y, y + top, y + h - bottom };
        int[] dh = { top, midH, bottom };
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                tile(dx[c], dy[r], dw[c], dh[r], cols[c], rows[r], colW[c], rowH[r], tw, th, cx0, cy0, cx1, cy1);
            }
        }
    }

    /** The region u, v, uw by vh of the texture repeated over x, y, w by h, inside the clip. */
    private static void tile(int x, int y, int w, int h, int u, int v, int uw, int vh, int texW, int texH, int cx0,
        int cy0, int cx1, int cy1) {
        if (w <= 0 || h <= 0 || uw <= 0 || vh <= 0) {
            return;
        }
        for (int ty = 0; ty < h; ty += vh) {
            for (int tx = 0; tx < w; tx += uw) {
                int x0 = Math.max(x + tx, cx0), y0 = Math.max(y + ty, cy0);
                int x1 = Math.min(x + Math.min(tx + uw, w), cx1), y1 = Math.min(y + Math.min(ty + vh, h), cy1);
                if (x1 > x0 && y1 > y0) {
                    Gui.func_146110_a(x0, y0, u + x0 - (x + tx), v + y0 - (y + ty), x1 - x0, y1 - y0, texW, texH);
                }
            }
        }
    }

    static void fill(int x0, int y0, int x1, int y1, int color) {
        Gui.drawRect(x0, y0, x1, y1, color);
    }

    static void horizontalLine(int x0, int x1, int y, int color) {
        if (x1 < x0) {
            int t = x0;
            x0 = x1;
            x1 = t;
        }
        fill(x0, y, x1 + 1, y + 1, color);
    }

    static void verticalLine(int x, int y0, int y1, int color) {
        if (y1 < y0) {
            int t = y0;
            y0 = y1;
            y1 = t;
        }
        fill(x, y0 + 1, x + 1, y1, color);
    }

    /** fakeItem: the item and its glint, no count or bar. */
    static void item(ItemStack stack, int x, int y) {
        if (stack == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        GL11.glPushMatrix();
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        ITEMS.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, x, y);
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glPopMatrix();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    static void enableScissor(int x0, int y0, int x1, int y1) {
        Minecraft mc = Minecraft.getMinecraft();
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x0 * scale, mc.displayHeight - y1 * scale, (x1 - x0) * scale, (y1 - y0) * scale);
    }

    static void disableScissor() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }
}
