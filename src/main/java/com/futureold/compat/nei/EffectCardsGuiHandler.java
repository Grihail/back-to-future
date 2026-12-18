package com.futureold.compat.nei;

import net.minecraft.client.gui.inventory.GuiContainer;

import com.futureold.ModConfig;
import com.futureold.client.EffectCards;
import com.futureold.mixins.early.client.AccessorInventoryEffectRenderer;

import codechicken.nei.api.INEIGuiAdapter;

/** NEI's item panel leaves free the effect cards, which 26.4 puts to the right of the inventory (client/EffectCards). */
public class EffectCardsGuiHandler extends INEIGuiAdapter {

    @Override
    public boolean hideItemPanelSlot(GuiContainer gui, int x, int y, int w, int h) {
        if (!ModConfig.modernInterface || !(gui instanceof AccessorInventoryEffectRenderer)
            || !((AccessorInventoryEffectRenderer) gui).futureold$showsEffects()) {
            return false;
        }
        for (int[] a : EffectCards.areas((EffectCards.Screen) gui)) {
            if (x < a[0] + a[2] && x + w > a[0] && y < a[1] + a[3] && y + h > a[1]) {
                return true;
            }
        }
        return false;
    }
}
