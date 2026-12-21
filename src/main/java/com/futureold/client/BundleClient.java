package com.futureold.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.IItemRenderer;

import org.apache.commons.lang3.math.Fraction;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;
import com.futureold.item.Bundles;
import com.futureold.item.ItemBundle;

/** Bundle client side: tooltip grid, wheel selection, open-bundle model and fullness bar. */
public final class BundleClient {

    public static final int WIDTH = 96;
    private static final int SLOT_SIZE = 24;
    private static final int BAR_HEIGHT = 13;
    private static final int BAR_FILL_MAX = 94;
    private static final int FULL_BAR_COLOR = 0xFF5454;
    private static final int BAR_COLOR = 0x7087FF;
    private static final ResourceLocation BAR_BORDER = sprite("bundle_progressbar_border");
    private static final ResourceLocation BAR_FILL = sprite("bundle_progressbar_fill");
    private static final ResourceLocation BAR_FULL = sprite("bundle_progressbar_full");
    private static final ResourceLocation SLOT_BACKGROUND = sprite("slot_background");
    private static final ResourceLocation HIGHLIGHT_BACK = sprite("slot_highlight_back");
    private static final ResourceLocation HIGHLIGHT_FRONT = sprite("slot_highlight_front");

    /** Items drawn by the tooltip and the open bundle (an own RenderItem: its z is the tooltip's). */
    private static final RenderItem ITEMS = new RenderItem();

    private static Slot lastHovered;
    private static double scrolledX;
    private static double scrolledY;
    /** The wheel's event was a bundle's (the creative list does not scroll then). */
    public static boolean wheelUsed;

    private BundleClient() {}

    private static ResourceLocation sprite(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/gui/bundle/" + name + ".png");
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    // ------------------------------------------------------------------ hover and wheel

    /** After a container screen is drawn: a bundle no longer hovered forgets its selection (onStopHovering). */
    public static void hovered(Slot slot) {
        if (lastHovered != null && lastHovered != slot) {
            unselect(lastHovered);
        }
        lastHovered = slot;
    }

    /** The screen closed (AbstractContainerScreen.onClose). */
    public static void closed() {
        if (lastHovered != null) {
            unselect(lastHovered);
        }
        lastHovered = null;
    }

    private static void unselect(Slot slot) {
        ItemStack s = slot.getStack();
        if (Bundles.is(s) && Bundles.selected(s) >= 0) {
            Bundles.toggleSelected(s, -1);
        }
    }

    /** Mouse wheel over a bundle in a container picks its selected item. */
    public static void mouseEvent(Slot hovered) {
        wheelUsed = false;
        int dwheel = Mouse.getEventDWheel();
        if (dwheel == 0 || hovered == null || !Bundles.is(hovered.getStack())) {
            return;
        }
        ItemStack bundle = hovered.getStack();
        int shown = Bundles.shownCount(bundle);
        if (shown == 0) {
            return;
        }
        wheelUsed = true;
        int wheel = onMouseScroll(0.0D, dwheel / 120.0D);
        if (wheel != 0) {
            int selected = Bundles.selected(bundle);
            int next = nextSelection(wheel, selected, shown);
            if (selected != next && next < shown) {
                Bundles.toggleSelected(bundle, next);
            }
        }
    }

    /** ScrollWheelHandler.onMouseScroll: whole steps of the wheel (y; x only if y is none). */
    private static int onMouseScroll(double x, double y) {
        if (scrolledX != 0.0D && Math.signum(x) != Math.signum(scrolledX)) {
            scrolledX = 0.0D;
        }
        if (scrolledY != 0.0D && Math.signum(y) != Math.signum(scrolledY)) {
            scrolledY = 0.0D;
        }
        scrolledX += x;
        scrolledY += y;
        int wx = (int) scrolledX;
        int wy = (int) scrolledY;
        scrolledX -= wx;
        scrolledY -= wy;
        return wy == 0 ? -wx : wy;
    }

    /** ScrollWheelHandler.getNextScrollWheelSelection. */
    private static int nextSelection(double wheel, int current, int limit) {
        int step = (int) Math.signum(wheel);
        current -= step;
        current = Math.max(-1, current);
        while (current < 0) {
            current += limit;
        }
        while (current >= limit) {
            current -= limit;
        }
        return current;
    }

    // ------------------------------------------------------------------ the tooltip's grid

    /** ClientBundleTooltip.getHeight. */
    public static int height(ItemStack bundle, FontRenderer font) {
        List<ItemStack> items = Bundles.items(bundle);
        if (items.isEmpty()) {
            return descriptionLines(font).size() * 9 + BAR_HEIGHT + 8;
        }
        return rows(items.size()) * SLOT_SIZE + BAR_HEIGHT + 8;
    }

    private static int rows(int size) {
        return (Math.min(12, size) + 3) / 4;
    }

    @SuppressWarnings("unchecked")
    private static List<String> descriptionLines(FontRenderer font) {
        return font.listFormattedStringToWidth(StatCollector.translateToLocal("futureold.bundle.empty.description"), WIDTH);
    }

    /** Draws the bundle's item grid and fullness bar inside a tooltip. */
    public static void draw(ItemStack bundle, FontRenderer font, int x, int y, int tooltipWidth) {
        Fraction weight = Bundles.weight(bundle);
        if (weight == null) {
            return;
        }
        List<ItemStack> items = Bundles.items(bundle);
        int left = x + (tooltipWidth - WIDTH) / 2;
        if (items.isEmpty()) {
            int ty = y;
            for (String line : descriptionLines(font)) {
                font.drawStringWithShadow(line, left, ty, 0xAAAAAA);
                ty += 9;
            }
            progressBar(font, left, y + descriptionLines(font).size() * 9 + 4, Fraction.ZERO);
            return;
        }
        boolean overflowing = items.size() > 12;
        int shownCount = Math.min(items.size(), Bundles.shownCount(items.size()));
        List<ItemStack> shown = items.subList(0, shownCount);
        int rows = rows(items.size());
        int xStart = left + WIDTH;
        int yStart = y + rows * SLOT_SIZE;
        int selected = Bundles.selected(bundle);
        int slotNumber = 1;
        for (int row = 1; row <= rows; row++) {
            for (int column = 1; column <= 4; column++) {
                int drawX = xStart - column * SLOT_SIZE;
                int drawY = yStart - row * SLOT_SIZE;
                if (overflowing && column * row == 1) {
                    int hidden = 0;
                    for (int i = shown.size(); i < items.size(); i++) {
                        hidden += items.get(i).stackSize;
                    }
                    String s = "+" + hidden;
                    font.drawStringWithShadow(s, drawX + 12 - font.getStringWidth(s) / 2, drawY + 10, 0xFFFFFF);
                } else if (shown.size() >= slotNumber) {
                    int index = shown.size() - slotNumber;
                    slot(shown.get(index), index == selected, drawX, drawY, font);
                    slotNumber++;
                }
            }
        }
        ItemStack sel = selected >= 0 && selected < items.size() ? items.get(selected) : null;
        if (sel != null) {
            selectedName(sel, font, x + tooltipWidth / 2 - 12, y - 15);
        }
        progressBar(font, left, y + rows * SLOT_SIZE + 4, weight);
    }

    private static void slot(ItemStack item, boolean highlight, int x, int y, FontRenderer font) {
        blit(highlight ? HIGHLIGHT_BACK : SLOT_BACKGROUND, x, y, SLOT_SIZE, SLOT_SIZE, 24, 24, 4);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.enableGUIStandardItemLighting();
        ITEMS.zLevel = 300.0F;
        ITEMS.renderItemAndEffectIntoGUI(font, mc().getTextureManager(), item, x + 4, y + 4);
        ITEMS.renderItemOverlayIntoGUI(font, mc().getTextureManager(), item, x + 4, y + 4);
        ITEMS.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        if (highlight) {
            blit(HIGHLIGHT_FRONT, x, y, SLOT_SIZE, SLOT_SIZE, 24, 24, 4);
        }
    }

    /** extractSelectedItemTooltip: the selected item's name in a tooltip of its own (placed as at a mouse there). */
    private static void selectedName(ItemStack item, FontRenderer font, int centerX, int y) {
        String name = item.getRarity().rarityColor + item.getDisplayName();
        int w = font.getStringWidth(name);
        int tx = Math.max(4, centerX - w / 2 + 12);
        int ty = Math.max(4, y - 12);
        tooltipBox(tx, ty, w, 8);
        font.drawStringWithShadow(name, tx, ty, 0xFFFFFF);
    }

    private static void progressBar(FontRenderer font, int x, int y, Fraction weight) {
        boolean full = weight.compareTo(Fraction.ONE) >= 0;
        int fill = Math.max(0, Math.min(BAR_FILL_MAX, mulAndTruncate(weight, BAR_FILL_MAX)));
        blit(full ? BAR_FULL : BAR_FILL, x + 1, y, fill, BAR_HEIGHT, 6, 6, 2);
        blit(BAR_BORDER, x, y, WIDTH, BAR_HEIGHT, 12, 12, 2);
        String text = weight.compareTo(Fraction.ZERO) == 0
            ? StatCollector.translateToLocal("futureold.bundle.empty")
            : full ? StatCollector.translateToLocal("futureold.bundle.full") : null;
        if (text != null) {
            font.drawStringWithShadow(text, x + 48 - font.getStringWidth(text) / 2, y + 3, 0xFFFFFF);
        }
    }

    /** Mth.mulAndTruncate. */
    private static int mulAndTruncate(Fraction f, int n) {
        return (int) ((long) f.getNumerator() * n / f.getDenominator());
    }

    /** A sprite drawn nine-sliced (its gui scaling: corners of the border, the rest stretched), at z 300. */
    private static void blit(ResourceLocation tex, int x, int y, int w, int h, int tw, int th, int border) {
        if (w <= 0 || h <= 0) {
            return;
        }
        mc().getTextureManager()
            .bindTexture(tex);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        int bl = Math.min(border, w / 2);
        int br = Math.min(border, w - bl);
        int bt = Math.min(border, h / 2);
        int bb = Math.min(border, h - bt);
        int[] xs = { x, x + bl, x + w - br, x + w };
        int[] ys = { y, y + bt, y + h - bb, y + h };
        int[] us = { 0, bl, tw - br, tw };
        int[] vs = { 0, bt, th - bb, th };
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (xs[i + 1] <= xs[i] || ys[j + 1] <= ys[j]) {
                    continue;
                }
                double u0 = us[i] / (double) tw, u1 = us[i + 1] / (double) tw;
                double v0 = vs[j] / (double) th, v1 = vs[j + 1] / (double) th;
                t.addVertexWithUV(xs[i], ys[j + 1], 300.0D, u0, v1);
                t.addVertexWithUV(xs[i + 1], ys[j + 1], 300.0D, u1, v1);
                t.addVertexWithUV(xs[i + 1], ys[j], 300.0D, u1, v0);
                t.addVertexWithUV(xs[i], ys[j], 300.0D, u0, v0);
            }
        }
        t.draw();
    }

    // ------------------------------------------------------------------ 1.7.10's tooltip with the grid

    /** Bundle tooltip without NEI: vanilla hovering text with the grid after the first line. */
    @SuppressWarnings("unchecked")
    public static void drawTooltip(GuiScreen screen, ItemStack stack, int mouseX, int mouseY) {
        Minecraft mc = mc();
        List<String> lines = stack.getTooltip(mc.thePlayer, mc.gameSettings.advancedItemTooltips);
        for (int k = 0; k < lines.size(); k++) {
            lines.set(k, (k == 0 ? stack.getRarity().rarityColor : EnumChatFormatting.GRAY) + lines.get(k));
        }
        FontRenderer font = stack.getItem()
            .getFontRenderer(stack);
        if (font == null) {
            font = mc.fontRenderer;
        }
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        int w = WIDTH;
        for (String s : lines) {
            w = Math.max(w, font.getStringWidth(s));
        }
        int image = height(stack, font);
        int h = 8 + 2 + image + (lines.size() - 1) * 10;
        int x = mouseX + 12;
        int y = mouseY - 12;
        if (x + w > screen.width) {
            x -= 28 + w;
        }
        if (y + h + 6 > screen.height) {
            y = screen.height - h - 6;
        }
        tooltipBox(x, y, w, h);
        int ty = y;
        for (int i = 0; i < lines.size(); i++) {
            font.drawStringWithShadow(lines.get(i), x, ty, -1);
            ty += 10;
            if (i == 0) {
                ty += 2;
                draw(stack, font, x, ty, w);
                ty += image;
            }
        }
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RenderHelper.enableStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
    }

    /** 1.7.10's tooltip background about a text area. */
    private static void tooltipBox(int x, int y, int w, int h) {
        int bg = 0xF0100010;
        gradient(x - 3, y - 4, x + w + 3, y - 3, bg, bg);
        gradient(x - 3, y + h + 3, x + w + 3, y + h + 4, bg, bg);
        gradient(x - 3, y - 3, x + w + 3, y + h + 3, bg, bg);
        gradient(x - 4, y - 3, x - 3, y + h + 3, bg, bg);
        gradient(x + w + 3, y - 3, x + w + 4, y + h + 3, bg, bg);
        int b1 = 0x505000FF;
        int b2 = (b1 & 0xFEFEFE) >> 1 | b1 & 0xFF000000;
        gradient(x - 3, y - 3 + 1, x - 3 + 1, y + h + 3 - 1, b1, b2);
        gradient(x + w + 2, y - 3 + 1, x + w + 3, y + h + 3 - 1, b1, b2);
        gradient(x - 3, y - 3, x + w + 3, y - 3 + 1, b1, b1);
        gradient(x - 3, y + h + 2, x + w + 3, y + h + 3, b2, b2);
    }

    /** Gui.drawGradientRect at z 300. */
    private static void gradient(int l, int t, int r, int b, int c1, int c2) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator tes = Tessellator.instance;
        tes.startDrawingQuads();
        tes.setColorRGBA(c1 >> 16 & 255, c1 >> 8 & 255, c1 & 255, c1 >>> 24);
        tes.addVertex(r, t, 300.0D);
        tes.addVertex(l, t, 300.0D);
        tes.setColorRGBA(c2 >> 16 & 255, c2 >> 8 & 255, c2 & 255, c2 >>> 24);
        tes.addVertex(l, b, 300.0D);
        tes.addVertex(r, b, 300.0D);
        tes.draw();
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    // ------------------------------------------------------------------ the item

    /** BundleItem.getBarWidth/getBarColor, after RenderItem.renderItemOverlayIntoGUI. */
    public static void drawBar(ItemStack stack, int x, int y) {
        if (!Bundles.is(stack)) {
            return;
        }
        Fraction weight = Bundles.weightSafe(stack);
        if (weight.compareTo(Fraction.ZERO) <= 0) {
            return;
        }
        int width = Math.min(1 + mulAndTruncate(weight, 12), 13);
        int color = weight.compareTo(Fraction.ONE) >= 0 ? FULL_BAR_COLOR : BAR_COLOR;
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        quad(x + 2, y + 13, 13, 2, 0);
        quad(x + 2, y + 13, width, 1, color);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void quad(int x, int y, int w, int h, int color) {
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorOpaque_I(color);
        t.addVertex(x, y, 0.0D);
        t.addVertex(x, y + h, 0.0D);
        t.addVertex(x + w, y + h, 0.0D);
        t.addVertex(x + w, y, 0.0D);
        t.draw();
    }

    /** The open bundle with its selected item, in screens (the item model's gui case with bundle/has_selected_item). */
    public static final class OpenRender implements IItemRenderer {

        private boolean inside;

        @Override
        public boolean handleRenderType(ItemStack item, ItemRenderType type) {
            return type == ItemRenderType.INVENTORY && !this.inside && Bundles.selectedItem(item) != null;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
            return false;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
            ItemStack selected = Bundles.selectedItem(item);
            ItemBundle bundle = (ItemBundle) item.getItem();
            icon(bundle.openIcon(false), 0.0D);
            if (selected != null) {
                this.inside = true;
                try {
                    GL11.glPushMatrix();
                    GL11.glTranslatef(0.0F, 0.0F, 10.0F);
                    GL11.glEnable(GL11.GL_LIGHTING);
                    ITEMS.zLevel = 0.0F;
                    ITEMS.renderItemAndEffectIntoGUI(mc().fontRenderer, mc().getTextureManager(), selected, 0, 0);
                    GL11.glDisable(GL11.GL_LIGHTING);
                    GL11.glPopMatrix();
                } finally {
                    this.inside = false;
                }
            }
            icon(bundle.openIcon(true), 30.0D);
        }

        private static void icon(IIcon icon, double z) {
            mc().getTextureManager()
                .bindTexture(TextureMap.locationItemsTexture);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            t.addVertexWithUV(0, 16, z, icon.getMinU(), icon.getMaxV());
            t.addVertexWithUV(16, 16, z, icon.getMaxU(), icon.getMaxV());
            t.addVertexWithUV(16, 0, z, icon.getMaxU(), icon.getMinV());
            t.addVertexWithUV(0, 0, z, icon.getMinU(), icon.getMinV());
            t.draw();
        }
    }

    /** Whether a hovered slot shows its tooltip while an item is carried (showTooltipWithItemInHand). */
    public static boolean tooltipWithItemInHand(GuiContainer gui, Slot slot) {
        return slot != null && Bundles.is(slot.getStack()) && mc().thePlayer.inventory.getItemStack() != null;
    }
}
