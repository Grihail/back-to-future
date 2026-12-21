package com.futureold.client.menu;

import net.minecraft.client.gui.GuiButton;

/** A 1.7.10 screen that can carry a Screen26 over it. */
public interface Screen26Host {

    Screen26 futureold$screen26();

    void futureold$setScreen26(Screen26 screen);

    /** A button pressed from the keyboard, as a click presses it (Forge's events, the sound, actionPerformed). */
    void futureold$press(GuiButton button);
}
