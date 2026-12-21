package com.futureold.client.advancement;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import com.futureold.advancement.Advancement;

/** One advancement tree on its background, scrolled by dragging and the wheel. */
final class AdvancementTab {

    private final AdvancementsScreen screen;
    final AdvancementTabType type;
    final int index;
    private final String background;
    private final ItemStack icon;
    final String title;
    private final AdvancementWidget root;
    private final Map<Advancement, AdvancementWidget> widgets = new LinkedHashMap<>();
    private double scrollX;
    private double scrollY;
    private int minX = Integer.MAX_VALUE;
    private int minY = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int maxY = Integer.MIN_VALUE;
    private float fade;
    private boolean centered;
    private AdvancementWidget hovered;

    private AdvancementTab(AdvancementsScreen screen, AdvancementTabType type, int index, AdvancementWidget root) {
        this.screen = screen;
        this.type = type;
        this.index = index;
        this.background = "backgrounds/" + root.advancement.display.background;
        this.icon = root.advancement.display.icon();
        this.title = I18n.format(root.advancement.display.title);
        this.root = root;
        addWidget(root);
    }

    void copyPosition(AdvancementTab source) {
        this.scrollX = source.scrollX;
        this.scrollY = source.scrollY;
        this.minX = source.minX;
        this.minY = source.minY;
        this.maxX = source.maxX;
        this.maxY = source.maxY;
        this.centered = source.centered;
    }

    Advancement getRootAdvancement() {
        return this.root.advancement;
    }

    void tick(int relativeMouseX, int relativeMouseY) {
        boolean hovering = false;
        if (relativeMouseX > 0 && relativeMouseX < 234 && relativeMouseY > 0 && relativeMouseY < 113) {
            int sx = MathHelper.floor_double(this.scrollX);
            int sy = MathHelper.floor_double(this.scrollY);
            for (AdvancementWidget widget : this.widgets.values()) {
                if (widget.isMouseOver(sx, sy, relativeMouseX, relativeMouseY)) {
                    hovering = true;
                    this.hovered = widget;
                    break;
                }
            }
        }
        if (hovering) {
            this.fade = MathHelper.clamp_float(this.fade + 0.06F, 0.0F, 0.3F);
        } else {
            this.fade = MathHelper.clamp_float(this.fade - 0.12F, 0.0F, 1.0F);
            this.hovered = null;
        }
    }

    void renderTab(int xo, int yo, boolean selected) {
        this.type.render(xo + this.type.getX(this.index), yo + this.type.getY(this.index), selected, this.index);
    }

    void renderIcon(int xo, int yo) {
        this.type.renderIcon(xo, yo, this.index, this.icon);
    }

    void renderContents(int windowLeft, int windowTop) {
        if (!this.centered) {
            this.scrollX = 117 - (this.maxX + this.minX) / 2;
            this.scrollY = 56 - (this.maxY + this.minY) / 2;
            this.centered = true;
        }
        GuiDraw.enableScissor(windowLeft, windowTop, windowLeft + 234, windowTop + 113);
        int sx = MathHelper.floor_double(this.scrollX);
        int sy = MathHelper.floor_double(this.scrollY);
        int left = sx % 16;
        int top = sy % 16;
        for (int x = -1; x <= 15; x++) {
            for (int y = -1; y <= 8; y++) {
                GuiDraw.blit(
                    this.background,
                    windowLeft + left + 16 * x,
                    windowTop + top + 16 * y,
                    0,
                    0,
                    16,
                    16,
                    16,
                    16);
            }
        }
        this.root.renderConnectivity(windowLeft + sx, windowTop + sy, true);
        this.root.renderConnectivity(windowLeft + sx, windowTop + sy, false);
        this.root.render(windowLeft + sx, windowTop + sy);
        GuiDraw.disableScissor();
    }

    /** extractTooltips: drawn at the window's inside (xo, yo: the window's corner). */
    void renderTooltips(int xo, int yo) {
        GL11.glPushMatrix();
        GL11.glTranslatef(xo + 9, yo + 18, 0.0F);
        GuiDraw.fill(0, 0, 234, 113, MathHelper.floor_float(this.fade * 255.0F) << 24);
        if (this.hovered != null) {
            int sx = MathHelper.floor_double(this.scrollX);
            int sy = MathHelper.floor_double(this.scrollY);
            this.hovered.renderHover(sx, sy, xo, this.screen.width);
        }
        GL11.glPopMatrix();
    }

    boolean isMouseOver(int xo, int yo, int mx, int my) {
        return this.type.isMouseOver(xo, yo, this.index, mx, my);
    }

    static AdvancementTab create(AdvancementsScreen screen, int index, Advancement root) {
        if (root.display == null || root.display.background == null) {
            return null;
        }
        AdvancementWidget rootWidget = new AdvancementWidget(root);
        for (AdvancementTabType type : AdvancementTabType.values()) {
            if (index < type.max) {
                return new AdvancementTab(screen, type, index, rootWidget);
            }
            index -= type.max;
        }
        return null;
    }

    void scroll(double x, double y) {
        if (canScrollHorizontally()) {
            this.scrollX = clamp(this.scrollX + x, -(this.maxX - 234), 0.0);
        }
        if (canScrollVertically()) {
            this.scrollY = clamp(this.scrollY + y, -(this.maxY - 113), 0.0);
        }
    }

    private static double clamp(double v, double min, double max) {
        return v < min ? min : v > max ? max : v;
    }

    boolean canScrollHorizontally() {
        return this.maxX - this.minX > 234;
    }

    boolean canScrollVertically() {
        return this.maxY - this.minY > 113;
    }

    void addAdvancement(Advancement a) {
        if (a.display != null) {
            addWidget(new AdvancementWidget(a));
        }
    }

    private void addWidget(AdvancementWidget widget) {
        this.widgets.put(widget.advancement, widget);
        this.minX = Math.min(this.minX, widget.x);
        this.maxX = Math.max(this.maxX, widget.x + 28);
        this.minY = Math.min(this.minY, widget.y);
        this.maxY = Math.max(this.maxY, widget.y + 27);
        for (AdvancementWidget other : this.widgets.values()) {
            other.attachToParent(this);
        }
    }

    AdvancementWidget getWidget(Advancement a) {
        return this.widgets.get(a);
    }
}
