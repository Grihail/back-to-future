package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;

import org.lwjgl.opengl.GL11;

/**
 * 26.4's PopupScreen (its Builder with a message and two buttons): the screen behind drawn as it is, the transparent
 * background over it, popup/background (nine-slice, border 6) 18 around the content; the content a column 12 apart in
 * the middle of the screen: the title in bold, the message wrapped to the width less 36, centered, the buttons a row 6
 * apart, as wide as fits (at most 150). Escape goes back to the screen behind.
 */
public final class Popup26 extends GuiScreen26.Content {

    private static final int WIDTH = 250, SPACING = 12, BORDER = 18, BUTTON_SPACING = 6;
    static final net.minecraft.util.ResourceLocation BACKGROUND = Menu26.sprite("popup/background");

    private final GuiScreen background;
    private final String title, message;
    private final String[] labels;
    private final Runnable[] actions;
    private final List<GuiButton> row = new ArrayList<>();
    private List<String> lines;
    private int top, contentWidth;

    private Popup26(GuiScreen screen, GuiScreen background, String title, String message, String[] labels,
        Runnable[] actions) {
        super(screen);
        this.background = background;
        this.title = title;
        this.message = message;
        this.labels = labels;
        this.actions = actions;
    }

    /** Builder(background, title).addMessage(message).addButton(Yes).addButton(No) */
    public static GuiScreen yesNo(GuiScreen background, String title, String message, Runnable yes, Runnable no) {
        return new GuiScreen26(
            s -> new Popup26(
                s,
                background,
                title,
                message,
                new String[] { I18n.format("gui.yes"), I18n.format("gui.no") },
                new Runnable[] { yes, no }));
    }

    @SuppressWarnings("unchecked")
    @Override
    public void init(List<GuiButton> buttons, int width, int height) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        this.background.setWorldAndResolution(this.mc, width, height);
        this.contentWidth = WIDTH - 2 * BORDER;
        this.lines = this.font()
            .listFormattedStringToWidth(this.message, this.contentWidth);
        int n = this.labels.length;
        int buttonWidth = Math.min((this.contentWidth - BUTTON_SPACING * (n - 1)) / n, 150);
        int rowWidth = n * buttonWidth + (n - 1) * BUTTON_SPACING;
        int contentHeight = this.font().FONT_HEIGHT + SPACING + this.lines.size() * this.font().FONT_HEIGHT + SPACING + 20;
        this.top = (height - contentHeight) / 2;
        int x = (width - rowWidth) / 2;
        this.row.clear();
        for (int i = 0; i < n; i++) {
            Button26 b = new Button26(i, x, this.top + contentHeight - 20, buttonWidth, 20, this.labels[i]);
            this.row.add(b);
            buttons.add(b);
            x += buttonWidth + BUTTON_SPACING;
        }
        this.initFocus();
    }

    /** The content's width: the widest of the title, the lines and the buttons' row. */
    private int layoutWidth() {
        int w = this.font()
            .getStringWidth("\u00a7l" + this.title);
        for (String l : this.lines) {
            w = Math.max(w, this.font().getStringWidth(l));
        }
        GuiButton first = this.row.get(0), last = this.row.get(this.row.size() - 1);
        return Math.max(w, last.xPosition + last.width - first.xPosition);
    }

    @Override
    protected List<Object> order() {
        return new ArrayList<>(this.row);
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        this.background.drawScreen(-1, -1, 0.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        // Screen.extractTransparentBackground over the screen behind
        Menu26.gradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int w = this.layoutWidth();
        int h = this.row.get(0).yPosition + 20 - this.top;
        int left = (this.width - w) / 2;
        Menu26.nineSlice(BACKGROUND, 236, 34, 6, left - BORDER, this.top - BORDER, w + 2 * BORDER, h + 2 * BORDER, 1.0F);
        int y = this.top;
        this.centered("\u00a7l" + this.title, y);
        y += this.font().FONT_HEIGHT + SPACING;
        for (String l : this.lines) {
            this.centered(l, y);
            y += this.font().FONT_HEIGHT;
        }
    }

    private void centered(String s, int y) {
        Menu26.text(this.font(), s, (this.width - this.font().getStringWidth(s)) / 2, y, 0xFFFFFF, 1.0F);
    }

    @Override
    public void action(GuiButton button) {
        if (this.row.contains(button)) {
            this.actions[button.id].run();
        }
    }

    /** onClose: the screen behind. */
    @Override
    protected void onEscape() {
        this.mc.displayGuiScreen(this.background);
    }
}
