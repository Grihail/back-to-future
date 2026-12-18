package com.futureold.client.menu;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.world.EnumDifficulty;

/** 1.7.10's world creation screen as 26.4's (CreateWorld26) reads and works it (MixinGuiCreateWorld). */
public interface CreateWorldHost {

    /** survival, hardcore or creative. */
    String futureold$gameMode();

    boolean futureold$hardcore();

    boolean futureold$structures();

    boolean futureold$bonusChest();

    boolean futureold$commands();

    /** The world type's id (WorldType.worldTypes). */
    int futureold$worldType();

    /** The save folder the world gets. */
    String futureold$folder();

    /** The new world's difficulty (not hard in hardcore: that is the screen's to show). */
    EnumDifficulty futureold$difficulty();

    void futureold$setDifficulty(EnumDifficulty difficulty);

    /** 1.7.10's "more world options": 26.4's World tab. */
    boolean futureold$moreOptions();

    /** Shows the World tab (true) or the Game tab, as 1.7.10's "more world options" button. */
    void futureold$showMoreOptions(boolean more);

    GuiScreen futureold$parent();
}
