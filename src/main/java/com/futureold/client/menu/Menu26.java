package com.futureold.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

/**
 * 26.4's GuiGraphics, as much as its title screen and world list use (client/menu): sprites of gui/menu (26.4's
 * gui/sprites, nine_slice with its border: corners as they are, edges and middle tiled), textures blitted with a
 * texture size (tiled where they repeat: the menu backgrounds), fills, and text with an alpha (a widget's fade) and
 * 26.4's clipping and scrolling of a label too wide for its place. Which input came last (26.4's InputType: a widget
 * is highlighted by the mouse over it, or by the keyboard's focus) is kept here.
 */
public final class Menu26 {

    /** Minecraft.getLastInputType: true after Tab or an arrow key, false once the mouse moves or clicks. */
    public static boolean keyboard;

    static final ResourceLocation BUTTON = sprite("button");
    static final ResourceLocation BUTTON_HIGHLIGHTED = sprite("button_highlighted");
    static final ResourceLocation BUTTON_DISABLED = sprite("button_disabled");
    static final ResourceLocation TEXT_FIELD = sprite("text_field");
    static final ResourceLocation TEXT_FIELD_HIGHLIGHTED = sprite("text_field_highlighted");
    static final ResourceLocation SCROLLER = sprite("scroller");
    static final ResourceLocation SCROLLER_BACKGROUND = sprite("scroller_background");
    static final ResourceLocation LANGUAGE = sprite("language");
    static final ResourceLocation JOIN = sprite("join");
    static final ResourceLocation JOIN_HIGHLIGHTED = sprite("join_highlighted");
    static final ResourceLocation MENU_BACKGROUND = sprite("menu_background");
    static final ResourceLocation MENU_LIST_BACKGROUND = sprite("menu_list_background");
    static final ResourceLocation HEADER_SEPARATOR = sprite("header_separator");
    static final ResourceLocation FOOTER_SEPARATOR = sprite("footer_separator");
    static final ResourceLocation TAB = sprite("tab");
    static final ResourceLocation TAB_HIGHLIGHTED = sprite("tab_highlighted");
    static final ResourceLocation TAB_SELECTED = sprite("tab_selected");
    static final ResourceLocation TAB_SELECTED_HIGHLIGHTED = sprite("tab_selected_highlighted");
    static final ResourceLocation TAB_HEADER_BACKGROUND = sprite("tab_header_background");
    static final ResourceLocation SLIDER = sprite("slider");
    static final ResourceLocation SLIDER_HIGHLIGHTED = sprite("slider_highlighted");
    static final ResourceLocation SLIDER_HANDLE = sprite("slider_handle");
    static final ResourceLocation SLIDER_HANDLE_HIGHLIGHTED = sprite("slider_handle_highlighted");
    static final ResourceLocation INWORLD_MENU_BACKGROUND = sprite("inworld_menu_background");
    static final ResourceLocation INWORLD_MENU_LIST_BACKGROUND = sprite("inworld_menu_list_background");
    static final ResourceLocation INWORLD_HEADER_SEPARATOR = sprite("inworld_header_separator");
    static final ResourceLocation INWORLD_FOOTER_SEPARATOR = sprite("inworld_footer_separator");
    /** StatsScreen's item list: the column headers, their sort arrows and icons, and the item's slot. */
    static final ResourceLocation STAT_HEADER = sprite("statistics/header");
    static final ResourceLocation STAT_SORT_UP = sprite("statistics/sort_up");
    static final ResourceLocation STAT_SORT_DOWN = sprite("statistics/sort_down");
    static final ResourceLocation STAT_BLOCK_MINED = sprite("statistics/block_mined");
    static final ResourceLocation STAT_ITEM_BROKEN = sprite("statistics/item_broken");
    static final ResourceLocation STAT_ITEM_CRAFTED = sprite("statistics/item_crafted");
    static final ResourceLocation STAT_ITEM_USED = sprite("statistics/item_used");
    static final ResourceLocation SLOT = sprite("container/slot");
    /** FaviconTexture.MISSING_LOCATION: a world without its icon. */
    static final ResourceLocation UNKNOWN_SERVER = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/misc/unknown_server.png");

    private static long lastMouse = Long.MIN_VALUE;

    private Menu26() {}

    static ResourceLocation sprite(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/gui/menu/" + name + ".png");
    }

    /** The mouse moved since the last frame: it is the last input again. */
    static void trackMouse(int mouseX, int mouseY) {
        long at = (long) mouseX << 32 | mouseY & 0xFFFFFFFFL;
        if (lastMouse != Long.MIN_VALUE && at != lastMouse) {
            keyboard = false;
        }
        lastMouse = at;
    }

    static void bind(ResourceLocation texture, float alpha) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, alpha);
    }

    /** A quad of the bound texture: x0..x1, y0..y1 with u0..u1, v0..v1. */
    static void quad(double x0, double y0, double x1, double y1, double u0, double v0, double u1, double v1) {
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x0, y1, 0.0D, u0, v1);
        t.addVertexWithUV(x1, y1, 0.0D, u1, v1);
        t.addVertexWithUV(x1, y0, 0.0D, u1, v0);
        t.addVertexWithUV(x0, y0, 0.0D, u0, v0);
        t.draw();
    }

    /** blitSprite of a stretched sprite: the whole texture over x, y, w, h. */
    static void sprite(ResourceLocation sprite, int x, int y, int w, int h, float alpha) {
        bind(sprite, alpha);
        quad(x, y, x + w, y + h, 0.0D, 0.0D, 1.0D, 1.0D);
    }

    /**
     * blit(texture, x, y, u, v, w, h, texW, texH): the texture's texels u..u+w, v..v+h of a texture taken as texW by
     * texH, repeating where it runs past its edge (1.7.10's textures repeat unless their .mcmeta clamps them).
     */
    public static void blit(ResourceLocation texture, int x, int y, float u, float v, int w, int h, int texW, int texH,
        float alpha) {
        bind(texture, alpha);
        quad(x, y, x + w, y + h, u / texW, v / texH, (u + w) / texW, (v + h) / texH);
    }

    /** A stretched part (u0..u1, v0..v1 of 0..1) of a texture over x, y, w, h. */
    static void stretch(ResourceLocation texture, int x, int y, int w, int h, double u1, double v1, float alpha) {
        bind(texture, alpha);
        quad(x, y, x + w, y + h, 0.0D, 0.0D, u1, v1);
    }

    /**
     * blitSprite of a nine_slice sprite of sw by sh with its border at w by h: the borders (each at most half the size)
     * as they are, the edges and the middle repeated (stretch_inner false).
     */
    static void nineSlice(ResourceLocation sprite, int sw, int sh, int border, int x, int y, int w, int h,
        float alpha) {
        nineSlice(sprite, sw, sh, border, x, y, w, h, alpha, false);
    }

    /** nine_slice with stretch_inner: the edges and the middle stretched, not repeated. */
    static void nineSlice(ResourceLocation sprite, int sw, int sh, int border, int x, int y, int w, int h, float alpha,
        boolean stretchInner) {
        nineSlice(sprite, sw, sh, border, border, border, border, x, y, w, h, alpha, stretchInner);
    }

    /** nine_slice with a border of its own on each side (left, top, right, bottom). */
    static void nineSlice(ResourceLocation sprite, int sw, int sh, int bl, int bt, int br, int bb, int x, int y, int w,
        int h, float alpha, boolean stretchInner) {
        if (w <= 0 || h <= 0) {
            return;
        }
        bind(sprite, alpha);
        int left = Math.min(bl, w / 2), right = Math.min(br, w / 2);
        int top = Math.min(bt, h / 2), bottom = Math.min(bb, h / 2);
        if (w == sw && h == sh) {
            quad(x, y, x + w, y + h, 0.0D, 0.0D, 1.0D, 1.0D);
            return;
        }
        int[] us = { 0, left, sw - right };
        int[] uw = { left, sw - left - right, right };
        int[] dx = { x, x + left, x + w - right };
        int[] dw = { left, w - left - right, right };
        int[] vs = { 0, top, sh - bottom };
        int[] vh = { top, sh - top - bottom, bottom };
        int[] dy = { y, y + top, y + h - bottom };
        int[] dh = { top, h - top - bottom, bottom };
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                if (stretchInner && (r == 1 || c == 1)) {
                    if (dw[c] > 0 && dh[r] > 0 && uw[c] > 0 && vh[r] > 0) {
                        quad(
                            dx[c],
                            dy[r],
                            dx[c] + dw[c],
                            dy[r] + dh[r],
                            (double) us[c] / sw,
                            (double) vs[r] / sh,
                            (double) (us[c] + uw[c]) / sw,
                            (double) (vs[r] + vh[r]) / sh);
                    }
                } else {
                    tile(dx[c], dy[r], dw[c], dh[r], us[c], vs[r], uw[c], vh[r], sw, sh);
                }
            }
        }
    }

    static final ResourceLocation TOOLTIP_BACKGROUND = sprite("tooltip/background");
    static final ResourceLocation TOOLTIP_FRAME = sprite("tooltip/frame");

    /**
     * A tooltip (Tooltip.create: lines of at most 170) as GuiGraphics draws it beside the mouse
     * (DefaultTooltipPositioner: 12 right, 12 up, kept on the screen).
     */
    static void tooltip(FontRenderer font, String text, int mouseX, int mouseY, int screenW, int screenH) {
        tooltip(font, text, mouseX, mouseY, screenW, screenH, null, false);
    }

    /**
     * A widget's tooltip (WidgetTooltipHolder): by the mouse over the widget (MenuTooltipPositioner: above or below
     * the widget, not over it), or, focused from the keyboard, under or over the widget's left edge
     * (BelowOrAboveWidgetTooltipPositioner); rect {x, y, w, h} is the widget's. Without a rect, beside the mouse.
     * TooltipRenderUtil's tooltip/background and tooltip/frame around it, white lines 10 apart and 2 more after the
     * first.
     */
    static void tooltip(FontRenderer font, String text, int mouseX, int mouseY, int screenW, int screenH, int[] rect,
        boolean byKeyboard) {
        @SuppressWarnings("unchecked")
        java.util.List<String> lines = font.listFormattedStringToWidth(text, 170);
        if (lines.isEmpty()) {
            return;
        }
        int w = 0;
        for (String l : lines) {
            w = Math.max(w, font.getStringWidth(l));
        }
        int h = (lines.size() == 1 ? -2 : 0) + lines.size() * 10;
        int x, y;
        if (rect == null) {
            x = mouseX + 12;
            y = mouseY - 12;
            if (x + w > screenW) {
                x = Math.max(x - 24 - w, 4);
            }
            if (y + h + 3 > screenH) {
                y = screenH - h - 3;
            }
        } else if (byKeyboard) {
            x = rect[0] + 3;
            y = rect[1] + rect[3] + 3 + 1;
            if (y + h + 3 > screenH) {
                y = rect[1] - h - 3 - 1;
            }
            if (x + w > screenW) {
                x = Math.max(rect[0] + rect[2] - w - 3, 4);
            }
        } else {
            x = mouseX + 12;
            y = mouseY;
            if (x + w > screenW - 5) {
                x = Math.max(mouseX - 12 - w, 9);
            }
            y += 3;
            int padded = h + 3 + 3;
            int top = rect[1], bottom = rect[1] + rect[3], height = rect[3];
            if (bottom + 3 + offset(0, 0, height) + padded <= screenH - 5) {
                y += offset(y, top, height);
            } else {
                y -= padded + offset(y, bottom, height);
            }
        }
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        nineSlice(TOOLTIP_BACKGROUND, 100, 100, 9, x - 12, y - 12, w + 24, h + 24, 1.0F);
        nineSlice(TOOLTIP_FRAME, 100, 100, 10, x - 12, y - 12, w + 24, h + 24, 1.0F, true);
        int ty = y;
        for (int i = 0; i < lines.size(); i++) {
            text(font, lines.get(i), x, ty, 0xFFFFFF, 1.0F);
            ty += 10 + (i == 0 ? 2 : 0);
        }
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    /** MenuTooltipPositioner.getOffset */
    private static int offset(int mouseY, int widgetY, int widgetHeight) {
        int distance = Math.min(Math.abs(mouseY - widgetY), widgetHeight);
        float t = (float) distance / widgetHeight;
        return Math.round(widgetHeight - 3 + t * (5.0F - (widgetHeight - 3)));
    }

    /**
     * Screen.extractBackground: out of a world, the panorama, its blur and menu_background over it; in a world, the
     * world blurred and inworld_menu_background. The menu background from top down (CreateWorldScreen's tabs have
     * their own header above it).
     */
    public static void background(int width, int height, int top) {
        Minecraft mc = Minecraft.getMinecraft();
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        if (mc.theWorld == null) {
            Panorama26.render(width, height);
        }
        MenuBlur.blur();
        blit(inWorld() ? INWORLD_MENU_BACKGROUND : MENU_BACKGROUND, 0, top, 0.0F, 0.0F, width, height, 32, 32, 1.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
    }

    static boolean inWorld() {
        return Minecraft.getMinecraft().theWorld != null;
    }

    public static ResourceLocation headerSeparator() {
        return inWorld() ? INWORLD_HEADER_SEPARATOR : HEADER_SEPARATOR;
    }

    public static ResourceLocation footerSeparator() {
        return inWorld() ? INWORLD_FOOTER_SEPARATOR : FOOTER_SEPARATOR;
    }

    public static ResourceLocation listBackground() {
        return inWorld() ? INWORLD_MENU_LIST_BACKGROUND : MENU_LIST_BACKGROUND;
    }

    /** The region u, v, uw by vh of the bound texture (sw by sh) repeated over x, y, w by h. */
    private static void tile(int x, int y, int w, int h, int u, int v, int uw, int vh, int sw, int sh) {
        if (w <= 0 || h <= 0 || uw <= 0 || vh <= 0) {
            return;
        }
        for (int ty = 0; ty < h; ty += vh) {
            int th = Math.min(vh, h - ty);
            for (int tx = 0; tx < w; tx += uw) {
                int tw = Math.min(uw, w - tx);
                quad(
                    x + tx,
                    y + ty,
                    x + tx + tw,
                    y + ty + th,
                    (double) u / sw,
                    (double) v / sh,
                    (double) (u + tw) / sw,
                    (double) (v + th) / sh);
            }
        }
    }

    static void fill(int x0, int y0, int x1, int y1, int argb) {
        Gui.drawRect(x0, y0, x1, y1, argb);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** fillGradient: from the top color to the bottom one (Gui.drawGradientRect). */
    static void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        net.minecraft.client.renderer.OpenGlHelper.glBlendFunc(770, 771, 1, 0);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        net.minecraft.client.renderer.Tessellator t = net.minecraft.client.renderer.Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA(top >> 16 & 255, top >> 8 & 255, top & 255, top >>> 24);
        t.addVertex(x1, y0, 0.0D);
        t.addVertex(x0, y0, 0.0D);
        t.setColorRGBA(bottom >> 16 & 255, bottom >> 8 & 255, bottom & 255, bottom >>> 24);
        t.addVertex(x0, y1, 0.0D);
        t.addVertex(x1, y1, 0.0D);
        t.draw();
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** ARGB.white(alpha) as 1.7.10's text color: none below what FontRenderer would draw opaque (alpha under 4). */
    static int color(int rgb, float alpha) {
        int a = MathHelper.ceiling_float_int(MathHelper.clamp_float(alpha, 0.0F, 1.0F) * 255.0F);
        return a < 4 ? 0 : a << 24 | rgb & 0xFFFFFF;
    }

    /** Text with its shadow, at an alpha (nothing when it is all but clear). */
    static void text(FontRenderer font, String s, int x, int y, int rgb, float alpha) {
        int c = color(rgb, alpha);
        if (c == 0) {
            return;
        }
        GL11.glEnable(GL11.GL_BLEND);
        OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        font.drawStringWithShadow(s, x, y, c);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** ComponentRenderUtils.clipText: a text wider than max cut to fit with "..." after it. */
    static String clip(FontRenderer font, String s, int max) {
        if (font.getStringWidth(s) <= max) {
            return s;
        }
        return font.trimStringToWidth(s, max - font.getStringWidth("...")) + "...";
    }

    /**
     * ActiveTextCollector.defaultScrollingHelper: a label centered between left and right, or, when wider, scrolling
     * back and forth inside them (cut by a scissor).
     */
    static void scrollingText(FontRenderer font, String s, int left, int right, int top, int bottom, int rgb,
        float alpha) {
        int width = font.getStringWidth(s);
        int textTop = (top + bottom - 9) / 2 + 1;
        int available = right - left;
        if (width > available) {
            int maxPosition = width - available;
            double time = Minecraft.getSystemTime() / 1000.0D;
            double period = Math.max(maxPosition * 0.5D, 3.0D);
            double a = Math.sin(Math.PI / 2.0D * Math.cos(Math.PI * 2.0D * time / period)) / 2.0D + 0.5D;
            double pos = maxPosition * a;
            scissor(left, top, right, bottom);
            text(font, s, left - (int) pos, textTop, rgb, alpha);
            endScissor();
        } else {
            int center = (left + right) / 2;
            int x = Math.max(left + width / 2, Math.min(center, right - width / 2));
            text(font, s, x - width / 2, textTop, rgb, alpha);
        }
    }

    /** AbstractScrollArea's scroll bar: scroller_background over the height, scroller (6 wide) at thumbY. */
    public static void scrollbar(int x, int y, int height, int thumbY, int thumbHeight) {
        nineSlice(SCROLLER_BACKGROUND, 6, 32, 1, x, y, 6, height, 1.0F);
        nineSlice(SCROLLER, 6, 32, 1, x, thumbY, 6, thumbHeight, 1.0F);
    }

    /** A list's rows (List26): the scissors of what is drawn in them stay inside clipTop to clipBottom. */
    private static int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;

    /** Clips what follows to the rows from top to bottom (a widget in a list), until unclip. */
    public static void clip(int top, int bottom) {
        clipTop = top;
        clipBottom = bottom;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        Minecraft mc = Minecraft.getMinecraft();
        scissor(0, top, mc.displayWidth, bottom);
    }

    public static void unclip() {
        clipTop = Integer.MIN_VALUE;
        clipBottom = Integer.MAX_VALUE;
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    /** The end of a scissor: back to the rows' clip, if any. */
    static void endScissor() {
        if (clipTop == Integer.MIN_VALUE) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        } else {
            scissor(0, clipTop, Minecraft.getMinecraft().displayWidth, clipBottom);
        }
    }

    /** enableScissor over x0, y0 to x1, y1 of the GUI (inside the rows' clip, if any). */
    static void scissor(int x0, int y0, int x1, int y1) {
        y0 = Math.max(y0, clipTop);
        y1 = Math.max(y0, Math.min(y1, clipBottom));
        Minecraft mc = Minecraft.getMinecraft();
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(
            x0 * scale,
            mc.displayHeight - y1 * scale,
            Math.max(0, x1 - x0) * scale,
            Math.max(0, y1 - y0) * scale);
    }
}
