package com.futureold.client.menu;

import java.util.function.Function;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/**
 * A screen of 26.4's that 1.7.10 has no screen for (the controls, the mouse settings, the world options): a plain
 * GuiScreen carrying its Screen26 (Screen26Host: the keys, clicks, wheel and ticks go to it, MixinGuiScreenMenu26),
 * which makes the buttons in initGui, draws under them and takes their presses.
 */
public class GuiScreen26 extends GuiScreen {

    /** A Screen26 that this screen carries: init makes the buttons, action takes a press. */
    public abstract static class Content extends Screen26 {

        protected Content(GuiScreen screen) {
            super(screen);
        }

        /** initGui: the buttons into the screen's list (and the screen's size). */
        public abstract void init(java.util.List<GuiButton> buttons, int width, int height);

        /** actionPerformed */
        public abstract void action(GuiButton button);

        /** doesGuiPauseGame */
        public boolean pauses() {
            return true;
        }
    }

    private final Content content;

    public GuiScreen26(Function<GuiScreen, Content> content) {
        this.content = content.apply(this);
    }

    @SuppressWarnings("unchecked")
    @Override
    public void initGui() {
        this.buttonList.clear();
        ((Screen26Host) this).futureold$setScreen26(this.content);
        this.content.init(this.buttonList, this.width, this.height);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        this.content.action(button);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        this.content.draw(mouseX, mouseY);
        super.drawScreen(mouseX, mouseY, partial);
        this.content.drawAfter(mouseX, mouseY);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return this.content.pauses();
    }
}
