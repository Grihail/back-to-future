package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionButton;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.GameSettings;

/**
 * 26.4's options screen (OptionsScreen: HeaderAndFooterLayout 61 and 33) over 1.7.10's GuiOptions
 * (MixinGuiOptions): its buttons, ids and actions stay. The header has the title and, 8 under it, 26.4's row of
 * 150-wide buttons (8 apart) with only the field of view slider (Slider26), in the middle: 1.7.10 has no Online...,
 * and its difficulty is hidden (the world's own is the world options', WorldOptions26, as 26.4); the contents, 30 under the header (or higher when the screen is
 * short), are 26.4's grid of two columns (150-wide buttons, 4 to each side and 4 under) with 1.7.10's buttons in
 * their 26.4 places — Super Secret Settings in Skin Customization's, Broadcast Settings in Accessibility's, Snooper
 * Settings in Telemetry's, Credits' empty; Done (200) in the footer. Escape saves the options and goes back to the
 * screen before (in a world, the pause menu), as 26.4.
 */
public final class Options26 extends Screen26 {

    private static final int HEADER = 61, FOOTER = 33;
    /** 1.7.10's ids in 26.4's grid, row by row (-1: a place without a 1.7.10 button). */
    private static final int[] GRID = { 8675309, 106, 101, 100, 102, 103, 105, 107, 104, -1 };

    private final GuiScreen parent;
    private java.util.Set<Integer> present = java.util.Collections.emptySet();

    public Options26(GuiOptions screen, GuiScreen parent) {
        super(screen);
        this.parent = parent;
    }

    /** initGui's end: 1.7.10's buttons made 26.4's at 26.4's places; other mods' stay theirs. */
    public void init(List<GuiButton> buttons, int width, int height) {
        this.buttons = buttons;
        this.width = width;
        this.height = height;
        int left = width / 2 - 154;
        int gridY = Math.min(HEADER + 30, height - FOOTER - GRID.length / 2 * 24);
        // a 1.7.10 button that is not there (Super Secret Settings, which some mods remove) or hidden leaves no gap
        java.util.Set<Integer> present = new java.util.HashSet<>();
        for (GuiButton b : buttons) {
            if (b.visible && (b.getClass() == GuiButton.class || b.getClass().getEnclosingClass() == GuiOptions.class)) {
                present.add(b.id);
            }
        }
        this.present = present;
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton b = buttons.get(i);
            GuiButton n = null;
            if (b instanceof GuiOptionSlider && b.getClass() == GuiOptionSlider.class
                && b.id == GameSettings.Options.FOV.returnEnumOrdinal()) {
                n = new Slider26((GuiOptionSlider) b, GameSettings.Options.FOV, width / 2 - 75, 29, 150);
            } else if (b.getClass() == GuiOptionButton.class && b.id == GameSettings.Options.DIFFICULTY.returnEnumOrdinal()) {
                // the world's difficulty is the world options' (WorldOptions26), as 26.4
                n = copy(b, left + 158, 29, 150);
                n.visible = false;
            } else if (b.id == 200 && b.getClass() == GuiButton.class) {
                n = copy(b, width / 2 - 100, height - FOOTER + 6, 200);
            } else if (b.getClass() == GuiButton.class || b.getClass().getEnclosingClass() == GuiOptions.class) {
                int slot = slot(b.id);
                if (slot >= 0) {
                    n = copy(b, left + slot % 2 * 158, gridY + slot / 2 * 24, 150);
                }
            }
            if (n != null) {
                buttons.set(i, n);
            }
        }
        this.initFocus();
    }

    /** The place of a 1.7.10 button in the grid: its order in GRID among the buttons there. */
    private int slot(int id) {
        int slot = 0;
        for (int g : GRID) {
            if (g == id) {
                return slot;
            }
            if (this.present.contains(g)) {
                slot++;
            }
        }
        return -1;
    }

    /** A 1.7.10 button's copy; Super Secret Settings keeps its own sound (a random sound of the world's). */
    private static Button26 copy(GuiButton b, int x, int y, int width) {
        Button26 n = b.getClass() == GuiButton.class || b instanceof GuiOptionButton ? Button26.of(b, x, y, width)
            : new Button26(b.id, x, y, width, 20, b.displayString) {

                @Override
                public void func_146113_a(SoundHandler sounds) {
                    b.func_146113_a(sounds);
                }
            };
        n.enabled = b.enabled;
        n.visible = b.visible;
        return n;
    }

    @Override
    protected List<Object> order() {
        List<Object> order = new ArrayList<>();
        for (GuiButton b : this.buttons) {
            if (b instanceof Button26 || b instanceof Slider26) {
                order.add(b);
            }
        }
        return order;
    }

    @Override
    public void draw(int mouseX, int mouseY) {
        Menu26.trackMouse(mouseX, mouseY);
        Menu26.background(this.width, this.height, 0);
        this.title(I18n.format("options.title"), 12);
    }

    @Override
    protected void onEscape() {
        this.mc.gameSettings.saveOptions();
        this.mc.displayGuiScreen(this.parent);
    }
}
