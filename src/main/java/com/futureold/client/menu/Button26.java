package com.futureold.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.ResourceLocation;

/**
 * 26.4's Button in place of a vanilla button of the title screen and the world list (same id, place and text, so the
 * screen's actionPerformed and other mods' events see it as before): the sprites widget/button, button_highlighted
 * and button_disabled (nine_slice 200 by 20), the label white, light grey when inactive, scrolling when too wide; it
 * is highlighted by the mouse over it, or by the keyboard's focus when the keyboard came last
 * (AbstractWidget.isHighlighted); its alpha is the title screen's fade.
 */
public class Button26 extends GuiButton {

    public float alpha = 1.0F;
    public boolean focused;
    /** Its tooltip (Tooltip.create), shown by its screen (Screen26) over it or while it has the keyboard's focus. */
    public String tooltip;
    /** In a list (List26): the rows' top and bottom, outside which it is neither drawn nor clicked. */
    public int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;

    public Button26(int id, int x, int y, int width, int height, String text) {
        super(id, x, y, width, height, text);
    }

    /** A vanilla button's copy at another place. */
    public static Button26 of(GuiButton b, int x, int y, int width) {
        Button26 n = new Button26(b.id, x, y, width, 20, b.displayString);
        n.enabled = b.enabled;
        n.visible = b.visible;
        return n;
    }

    public boolean isHighlighted(int mouseX, int mouseY) {
        return Menu26.keyboard ? this.focused : this.isMouseOver(mouseX, mouseY);
    }

    public boolean isMouseOver(int mouseX, int mouseY) {
        return mouseY >= this.clipTop && mouseY < this.clipBottom
            && mouseX >= this.xPosition
            && mouseY >= this.yPosition
            && mouseX < this.xPosition + this.width
            && mouseY < this.yPosition + this.height;
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        return this.enabled && this.visible && this.isMouseOver(mouseX, mouseY);
    }

    /** Wholly outside its list's rows. */
    public boolean clippedAway() {
        return this.yPosition >= this.clipBottom || this.yPosition + this.height <= this.clipTop;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!this.visible || this.clippedAway()) {
            return;
        }
        boolean clip = this.yPosition < this.clipTop || this.yPosition + this.height > this.clipBottom;
        if (clip) {
            Menu26.clip(this.clipTop, this.clipBottom);
        }
        this.drawClipped(mc, mouseX, mouseY);
        if (clip) {
            Menu26.unclip();
        }
    }

    protected void drawClipped(Minecraft mc, int mouseX, int mouseY) {
        this.field_146123_n = this.isMouseOver(mouseX, mouseY);
        Cursors26.widget(this.field_146123_n, this.enabled);
        ResourceLocation sprite = !this.enabled ? Menu26.BUTTON_DISABLED
            : this.isHighlighted(mouseX, mouseY) ? Menu26.BUTTON_HIGHLIGHTED : Menu26.BUTTON;
        Menu26.nineSlice(
            sprite,
            200,
            20,
            this.enabled ? 3 : 1,
            this.xPosition,
            this.yPosition,
            this.width,
            this.height,
            this.alpha);
        this.mouseDragged(mc, mouseX, mouseY);
        this.drawContents(mc);
    }

    /** extractDefaultLabel: the label within 2 of each side. */
    protected void drawContents(Minecraft mc) {
        Menu26.scrollingText(
            mc.fontRenderer,
            this.displayString,
            this.xPosition + 2,
            this.xPosition + this.width - 2,
            this.yPosition,
            this.yPosition + this.height,
            this.enabled ? 0xFFFFFF : 0xA0A0A0,
            this.alpha);
    }

    /**
     * SpriteIconButton of CommonButtons.language: icon only, icon/language (15 by 15) centered; its tooltip
     * (options.language.tooltip) is the screen's to draw.
     */
    public static class Icon extends Button26 {

        private final ResourceLocation icon;
        private final int iconSize;

        public Icon(int id, int x, int y, int size, ResourceLocation icon, int iconSize) {
            super(id, x, y, size, size, "");
            this.icon = icon;
            this.iconSize = iconSize;
        }

        static Icon language(GuiButton b, int x, int y) {
            Icon n = new Icon(b.id, x, y, 20, Menu26.LANGUAGE, 15);
            n.enabled = b.enabled;
            n.visible = b.visible;
            return n;
        }

        @Override
        protected void drawContents(Minecraft mc) {
            int x = this.xPosition + this.width / 2 - this.iconSize / 2;
            int y = this.yPosition + this.height / 2 - this.iconSize / 2;
            Menu26.sprite(this.icon, x, y, this.iconSize, this.iconSize, this.alpha);
        }
    }
}
