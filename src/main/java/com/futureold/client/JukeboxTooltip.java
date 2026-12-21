package com.futureold.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import com.futureold.block.Jukebox;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Adds "Playing Next" to the tooltip of the disc that plays next in a jukebox chest. */
public final class JukeboxTooltip {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTooltip(ItemTooltipEvent event) {
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        Container menu = screen instanceof GuiContainer ? ((GuiContainer) screen).inventorySlots : null;
        if (menu instanceof Jukebox.Menu) {
            int next = ((Jukebox.Menu) menu).futureold$playingNextPos();
            if (next >= 0 && menu.getSlot(next)
                .getStack() == event.itemStack) {
                event.toolTip.add(EnumChatFormatting.WHITE + StatCollector.translateToLocal("record.playingNext"));
            }
        }
    }
}
