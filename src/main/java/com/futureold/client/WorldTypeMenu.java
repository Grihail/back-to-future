package com.futureold.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldType;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.futureold.ModConfig;
import com.futureold.client.menu.Button26;
import com.futureold.client.menu.Menu26;
import com.futureold.worldgen.platform.WorldTypes26;

/**
 * The drop-down list of world types under the world type button of the world creation screen, in place of 1.7.10's
 * cycling (not 26.3: its button cycles too). The screen keeps its button; the list only opens from it, draws over the
 * screen and takes the clicks while open (`MixinGuiCreateWorld`). Order: 26.3's type first, then the others by id, each
 * as 1.7.10 lists them (present and to be made). Its rows are the game's buttons (26.4's, client/menu/Button26, or
 * 1.7.10's with ModConfig.modernInterface false), as wide as the type button and right under it (over it when there
 * is more room there), the current type's inactive; rows past the screen scroll with the wheel, beside 26.4's scroll
 * bar.
 */
public final class WorldTypeMenu {

    private static final int ROW = 20, BAR = 6;

    private int[] ids = new int[0];
    private int x, y, width, visible, scroll;
    private boolean open;

    public boolean isOpen() {
        return open;
    }

    public void close() {
        open = false;
    }

    /** Opens under the button, or over it when there is more room there; rows past the screen scroll. */
    public void open(GuiButton button, int screenHeight, FontRenderer font) {
        ids = order();
        x = button.xPosition;
        width = button.width;
        int below = screenHeight - 2 - (button.yPosition + button.height);
        int above = button.yPosition - 2;
        int need = ids.length * ROW;
        boolean under = below >= need || below >= above;
        visible = Math.max(1, Math.min(ids.length, (under ? below : above) / ROW));
        y = under ? button.yPosition + button.height : button.yPosition - visible * ROW;
        scroll = 0;
        Mouse.getDWheel();
        open = true;
    }

    /** A click while open: the type clicked, or -1 outside the rows. Closes the list either way. */
    public int click(int mx, int my) {
        int row = row(mx, my);
        open = false;
        if (row < 0) {
            return -1;
        }
        click();
        return ids[row + scroll];
    }

    public void draw(Minecraft mc, int mx, int my, int current) {
        if (!open) {
            return;
        }
        int wheel = Mouse.getDWheel();
        if (wheel != 0) {
            scroll = Math.max(0, Math.min(ids.length - visible, scroll - Integer.signum(wheel)));
        }
        boolean bar = ids.length > visible;
        int rowWidth = bar ? width - BAR : width;
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, 0.0F, 300.0F);
        for (int r = 0; r < visible; r++) {
            int id = ids[r + scroll];
            int ry = y + r * ROW;
            GuiButton b;
            if (ModConfig.modernInterface) {
                b = new Button26(id, x, ry, rowWidth, ROW, name(id));
            } else {
                String s = name(id);
                if (mc.fontRenderer.getStringWidth(s) > rowWidth - 8) {
                    s = mc.fontRenderer.trimStringToWidth(s, rowWidth - 8 - mc.fontRenderer.getStringWidth("..."))
                        + "...";
                }
                b = new GuiButton(id, x, ry, rowWidth, ROW, s);
            }
            boolean hovered = row(mx, my) == r;
            b.enabled = id != current;
            if (b instanceof Button26) {
                ((Button26) b).focused = hovered;
            }
            b.drawButton(mc, mx, hovered ? my : Integer.MIN_VALUE);
        }
        if (bar) {
            int h = visible * ROW;
            int thumb = Math.max(32, h * visible / ids.length);
            int ty = y + (h - thumb) * scroll / (ids.length - visible);
            if (ModConfig.modernInterface) {
                Menu26.scrollbar(x + rowWidth, y, h, ty, thumb);
            } else {
                Gui.drawRect(x + rowWidth, y, x + width, y + h, 0xFF000000);
                Gui.drawRect(x + rowWidth, ty, x + width, ty + thumb, 0xFF808080);
                Gui.drawRect(x + rowWidth, ty, x + width - 1, ty + thumb - 1, 0xFFC0C0C0);
            }
        }
        GL11.glPopMatrix();
    }

    private int row(int mx, int my) {
        int rowWidth = ids.length > visible ? width - BAR : width;
        if (mx < x || mx >= x + rowWidth || my < y || my >= y + visible * ROW) {
            return -1;
        }
        return (my - y) / ROW;
    }

    private static String name(int id) {
        return I18n.format(WorldType.worldTypes[id].getTranslateName());
    }

    private static void click() {
        Minecraft.getMinecraft()
            .getSoundHandler()
            .playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
    }

    /** The types to list: 26.3's first, then every other one 1.7.10 would cycle through, by id. */
    static int[] order() {
        List<Integer> list = new ArrayList<>();
        int first = WorldTypes26.first() != null ? WorldTypes26.first().getWorldTypeID() : -1;
        if (first >= 0) {
            list.add(first);
        }
        for (int id = 0; id < WorldType.worldTypes.length; id++) {
            WorldType type = WorldType.worldTypes[id];
            if (type == WorldType.DEFAULT && WorldTypes26.replacesDefault()) {
                // the low type in "Default"'s place
                type = WorldTypes26.low;
            } else if (type == WorldTypes26.low && WorldTypes26.replacesDefault()) {
                continue;
            }
            int at = type == null ? -1 : type.getWorldTypeID();
            if (at != first && type != null && type.getCanBeCreated() && WorldTypes26.listed(type) && !list.contains(at)) {
                list.add(at);
            }
        }
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i);
        }
        return out;
    }
}
