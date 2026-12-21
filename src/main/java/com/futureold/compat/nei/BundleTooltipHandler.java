package com.futureold.compat.nei;

import java.awt.Dimension;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.futureold.client.BundleClient;
import com.futureold.item.Bundles;

import codechicken.lib.gui.GuiDraw;
import codechicken.nei.guihook.GuiContainerManager;
import codechicken.nei.guihook.IContainerTooltipHandler;

/** Shows a bundle's item grid in NEI tooltips, also while an item is carried. */
public class BundleTooltipHandler implements IContainerTooltipHandler {

    @Override
    public List<String> handleTooltip(GuiContainer gui, int mouseX, int mouseY, List<String> tooltip) {
        if (!tooltip.isEmpty() || gui == null) {
            return tooltip;
        }
        Slot slot = GuiContainerManager.getSlotMouseOver(gui);
        if (BundleClient.tooltipWithItemInHand(gui, slot)) {
            ItemStack stack = slot.getStack();
            List<String> lines = GuiContainerManager.itemDisplayNameMultiline(stack, gui, true);
            addGrid(stack, lines);
            return lines;
        }
        return tooltip;
    }

    @Override
    public List<String> handleItemTooltip(GuiContainer gui, ItemStack stack, int mouseX, int mouseY,
        List<String> tooltip) {
        if (Bundles.is(stack) && !tooltip.isEmpty()) {
            addGrid(stack, tooltip);
        }
        return tooltip;
    }

    private static void addGrid(ItemStack stack, List<String> lines) {
        Grid grid = new Grid(stack.copy(), lines);
        lines.add(Math.min(1, lines.size()), GuiDraw.TOOLTIP_HANDLER + GuiDraw.getTipLineId(grid));
    }

    /** The grid as NEI's tooltip line: its size, and drawn centered in the tooltip's width. */
    private static final class Grid implements GuiDraw.ITooltipLineHandler {

        private final ItemStack bundle;
        private final List<String> lines;

        Grid(ItemStack bundle, List<String> lines) {
            this.bundle = bundle;
            this.lines = lines;
        }

        private static FontRenderer font() {
            return Minecraft.getMinecraft().fontRenderer;
        }

        @Override
        public Dimension getSize() {
            return new Dimension(BundleClient.WIDTH, BundleClient.height(this.bundle, font()));
        }

        @Override
        public void draw(int x, int y) {
            // the tooltip's width: its texts' and other lines' (NEI draws each line at the left)
            int w = BundleClient.WIDTH;
            for (String s : this.lines) {
                GuiDraw.ITooltipLineHandler other = GuiDraw.getTipLine(s);
                w = Math.max(w, other == null ? font().getStringWidth(s) : other == this ? 0 : other.getSize().width);
            }
            BundleClient.draw(this.bundle, font(), x, y, w);
        }
    }
}
