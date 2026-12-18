package com.futureold.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

/**
 * The effect cards beside an inventory, as 26.4's EffectsInInventory: the inventory stays in the middle (1.7.10 moved
 * it 60 pixels to the right), the cards go to its right, as wide as their text where there is room for 120 pixels,
 * else squares of 32 with the text in a tooltip; none where there is not room even for those.
 *
 * Drawn once, after the screen's background and before its slots (MixinGuiContainer); the tooltip last, at the end of
 * GuiContainer.drawScreen. Every call of InventoryEffectRenderer's own drawing (vanilla's and Hodgepodge's) draws
 * nothing (MixinInventoryEffectRenderer).
 */
public final class EffectCards {

    private static final ResourceLocation BACKGROUND = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/gui/inventory/effect_background.png");
    private static final ResourceLocation AMBIENT = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/gui/inventory/effect_background_ambient.png");
    /** 1.7.10's sheet of the effects' icons. */
    private static final ResourceLocation ICONS = new ResourceLocation("textures/gui/container/inventory.png");
    private static final int SIZE = 32;
    private static final int SPACING = 7;
    private static final int BORDER = 4;

    /** What the mixin gives of its screen. */
    public interface Screen {

        int futureold$left();

        int futureold$top();

        int futureold$imageWidth();

        int futureold$width();

        FontRenderer futureold$font();
    }

    /** The text to show by the mouse at the end of the frame, or null. */
    private static List<String> tooltip;

    private EffectCards() {}

    /** Where the cards begin, and how wide they may be (0: none). */
    private static int x0(Screen s) {
        return s.futureold$left() + s.futureold$imageWidth() + 2;
    }

    private static int maxWidth(Screen s) {
        int available = s.futureold$width() - x0(s);
        return available >= 120 ? available - SPACING : available >= SIZE ? SIZE : 0;
    }

    private static List<PotionEffect> effects() {
        Collection<?> active = Minecraft.getMinecraft().thePlayer.getActivePotionEffects();
        List<PotionEffect> list = new ArrayList<>();
        for (Object o : active) {
            PotionEffect e = (PotionEffect) o;
            if (e.getPotionID() >= 0 && e.getPotionID() < Potion.potionTypes.length
                && Potion.potionTypes[e.getPotionID()] != null) {
                list.add(e);
            }
        }
        list.sort(EffectCards::compare);
        return list;
    }

    /** MobEffectInstance.compareTo: long and ambient ones by color, the rest the shortest first. */
    private static int compare(PotionEffect a, PotionEffect b) {
        int color = Integer.compare(color(a), color(b));
        if ((a.getDuration() <= 32147 || b.getDuration() <= 32147) && (!a.getIsAmbient() || !b.getIsAmbient())) {
            int c = Boolean.compare(a.getIsAmbient(), b.getIsAmbient());
            if (c == 0) {
                c = Boolean.compare(a.getIsPotionDurationMax(), b.getIsPotionDurationMax());
            }
            if (c == 0) {
                c = Integer.compare(a.getDuration(), b.getDuration());
            }
            return c != 0 ? c : color;
        }
        int c = Boolean.compare(a.getIsAmbient(), b.getIsAmbient());
        return c != 0 ? c : color;
    }

    private static int color(PotionEffect e) {
        return Potion.potionTypes[e.getPotionID()].getLiquidColor();
    }

    private static int yStep(int count) {
        return count > 5 ? 132 / (count - 1) : 33;
    }

    /** The card areas: x, y, width, height each. */
    public static List<int[]> areas(Screen s) {
        List<int[]> out = new ArrayList<>();
        int max = maxWidth(s);
        if (max == 0) {
            return out;
        }
        List<PotionEffect> list = effects();
        int x = x0(s);
        int y = s.futureold$top();
        int step = yStep(list.size());
        for (PotionEffect e : list) {
            out.add(new int[] { x, y, cardWidth(s.futureold$font(), e, max), SIZE });
            y += step;
        }
        return out;
    }

    private static int cardWidth(FontRenderer font, PotionEffect e, int max) {
        if (!Potion.potionTypes[e.getPotionID()].shouldRenderInvText(e)) {
            return SIZE;
        }
        int name = SIZE + font.getStringWidth(name(e)) + SPACING;
        int duration = SIZE + font.getStringWidth(duration(e)) + SPACING;
        return Math.min(max, Math.max(name, duration));
    }

    /** The name, with the level from II to X. */
    private static String name(PotionEffect e) {
        String name = I18n.format(Potion.potionTypes[e.getPotionID()].getName());
        int amp = e.getAmplifier();
        return amp >= 1 && amp <= 9 ? name + " " + I18n.format("enchantment.level." + (amp + 1)) : name;
    }

    /** MobEffectUtil.formatDuration: mm:ss or hh:mm:ss; 1.7.10's longest ("**:**") as 26.4's infinite. */
    private static String duration(PotionEffect e) {
        if (e.getIsPotionDurationMax()) {
            return "\u221e";
        }
        int seconds = e.getDuration() / 20;
        int minutes = seconds / 60;
        int hours = minutes / 60;
        return hours > 0 ? String.format("%02d:%02d:%02d", hours, minutes % 60, seconds % 60)
            : String.format("%02d:%02d", minutes, seconds % 60);
    }

    public static void draw(InventoryEffectRenderer screen, int mouseX, int mouseY) {
        tooltip = null;
        Screen s = (Screen) screen;
        int max = maxWidth(s);
        List<PotionEffect> list = effects();
        if (max == 0 || list.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = s.futureold$font();
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        int x = x0(s);
        int y = s.futureold$top();
        int step = yStep(list.size());
        for (PotionEffect e : list) {
            Potion potion = Potion.potionTypes[e.getPotionID()];
            int w = cardWidth(font, e, max);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            background(mc, e.getIsAmbient() ? AMBIENT : BACKGROUND, x, y, w);
            boolean compact = true;
            String name = name(e);
            if (potion.shouldRenderInvText(e)) {
                int room = w - SIZE - SPACING;
                if (room > 0) {
                    compact = font.getStringWidth(name) > room;
                    font.drawStringWithShadow(compact ? clip(font, name, room) : name, x + SIZE, y + 7, 0xFFFFFF);
                    font.drawStringWithShadow(duration(e), x + SIZE, y + 16, 0x808080);
                }
                if (compact && mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + step) {
                    tooltip = Arrays.asList(name, "\u00a77" + duration(e));
                }
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            if (potion.hasStatusIcon()) {
                mc.getTextureManager()
                    .bindTexture(ICONS);
                int i = potion.getStatusIconIndex();
                screen.drawTexturedModalRect(x + 7, y + 7, i % 8 * 18, 198 + i / 8 * 18, 18, 18);
            }
            // Mods draw their icons at 1.7.10's place, a pixel left of 26.4's
            potion.renderInventoryEffect(x + 1, y, e, mc);
            y += step;
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (!blend) {
            GL11.glDisable(GL11.GL_BLEND);
        }
    }

    /** ComponentRenderUtils.clipText: what fits, and an ellipsis. */
    private static String clip(FontRenderer font, String text, int width) {
        String dots = "...";
        return font.trimStringToWidth(text, width - font.getStringWidth(dots)) + dots;
    }

    /** The nine-slice sprite, 32 high: the borders as they are, the middle repeated. */
    private static void background(Minecraft mc, ResourceLocation sprite, int x, int y, int w) {
        mc.getTextureManager()
            .bindTexture(sprite);
        int left = Math.min(BORDER, w / 2);
        int right = Math.min(BORDER, w - left);
        Gui.func_146110_a(x, y, 0, 0, left, SIZE, SIZE, SIZE);
        int inner = SIZE - 2 * BORDER;
        for (int i = left; i < w - right; i += inner) {
            Gui.func_146110_a(x + i, y, BORDER, 0, Math.min(inner, w - right - i), SIZE, SIZE, SIZE);
        }
        Gui.func_146110_a(x + w - right, y, SIZE - right, 0, right, SIZE, SIZE, SIZE);
    }

    /** The tooltip of a compact card under the mouse, taken once. */
    public static List<String> takeTooltip() {
        List<String> t = tooltip;
        tooltip = null;
        return t;
    }
}
