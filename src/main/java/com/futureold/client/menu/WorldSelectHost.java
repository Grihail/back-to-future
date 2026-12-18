package com.futureold.client.menu;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/** 1.7.10's world list screen as 26.4's world list (WorldSelect26) works it (MixinGuiSelectWorld). */
public interface WorldSelectHost {

    /** The screen's 26.4 list, null before its initGui. */
    WorldSelect26 futureold$worldSelect();

    /** The selected world's index in the screen's save list (-1: none), which its buttons act on. */
    void futureold$setSelected(int index);

    /** The screen this one returns to. */
    GuiScreen futureold$parent();

    /** A button pressed from the keyboard, as a click presses it (Forge's events, the sound, actionPerformed). */
    void futureold$press(GuiButton button);
}
