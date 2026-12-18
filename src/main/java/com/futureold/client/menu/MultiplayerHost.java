package com.futureold.client.menu;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ServerSelectionList;

/** 1.7.10's multiplayer screen as 26.4's (Multiplayer26) reads it (MixinGuiMultiplayer). */
public interface MultiplayerHost {

    /** 1.7.10's list: its entries (saved servers, the LAN header, LAN worlds) and the selected index. */
    ServerSelectionList futureold$list();

    /** Its row count (ServerSelectionList.getSize). */
    int futureold$size();

    GuiScreen futureold$parent();
}
