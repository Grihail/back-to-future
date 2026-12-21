package com.futureold.client.advancement;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.advancement.Advancement;

/** Toasts in the top right corner, sliding in and out; drawn where 1.7.10 drew its achievement window. */
public final class Toasts {

    private static final int SLOT_COUNT = 5;
    private static final long SLIDE_MS = 600L;
    private static final List<Instance> VISIBLE = new ArrayList<>();
    private static final BitSet OCCUPIED = new BitSet(SLOT_COUNT);
    private static final Deque<AdvancementToast> QUEUED = new ArrayDeque<>();

    private Toasts() {}

    static void add(AdvancementToast toast) {
        QUEUED.add(toast);
    }

    static void clear() {
        OCCUPIED.clear();
        VISIBLE.clear();
        QUEUED.clear();
    }

    /** update and extractRenderState, each frame. */
    public static void render() {
        Minecraft mc = Minecraft.getMinecraft();
        update(mc);
        if (VISIBLE.isEmpty() || mc.gameSettings.hideGUI) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        GL11.glViewport(0, 0, mc.displayWidth, mc.displayHeight);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0D, sr.getScaledWidth_double(), sr.getScaledHeight_double(), 0.0D, 1000.0D, 3000.0D);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glTranslatef(0.0F, 0.0F, -2000.0F);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_LIGHTING);
        for (Instance t : VISIBLE) {
            t.render(mc, sr.getScaledWidth());
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void update(Minecraft mc) {
        boolean soundPlayed = false;
        for (Iterator<Instance> it = VISIBLE.iterator(); it.hasNext();) {
            Instance t = it.next();
            boolean before = t.show;
            t.update();
            if (t.show != before && !soundPlayed) {
                soundPlayed = true;
                play(mc, t.show ? "ui.toast.in" : "ui.toast.out");
            }
            if (t.finished) {
                OCCUPIED.clear(t.slot, t.slot + 1);
                it.remove();
            }
        }
        boolean challengePlayed = false;
        while (!QUEUED.isEmpty() && OCCUPIED.cardinality() < SLOT_COUNT) {
            int slot = OCCUPIED.nextClearBit(0);
            AdvancementToast toast = QUEUED.poll();
            VISIBLE.add(new Instance(toast, slot));
            OCCUPIED.set(slot);
            if (toast.isChallenge() && !challengePlayed) {
                challengePlayed = true;
                play(mc, "ui.toast.challenge_complete");
            }
        }
    }

    /** SimpleSoundInstance.forUI: whole volume, heard everywhere. */
    private static void play(Minecraft mc, String name) {
        mc.getSoundHandler()
            .playSound(new UiSound(new ResourceLocation(FutureOld.MOD_ID, name)));
    }

    private static final class UiSound extends PositionedSound {

        UiSound(ResourceLocation location) {
            super(location);
            this.volume = 1.0F;
            this.field_147663_c = 1.0F;
            this.field_147666_i = ISound.AttenuationType.NONE;
        }
    }

    /** ToastInstance. */
    private static final class Instance {

        final AdvancementToast toast;
        final int slot;
        long animationStart = -1L;
        long fullyVisibleAt = -1L;
        long fullyVisibleFor;
        boolean show;
        float visiblePortion;
        boolean finished;

        Instance(AdvancementToast toast, int slot) {
            this.toast = toast;
            this.slot = slot;
        }

        void update() {
            long now = Minecraft.getSystemTime();
            if (this.animationStart == -1L) {
                this.animationStart = now;
                this.show = true;
            }
            if (this.show && now - this.animationStart <= SLIDE_MS) {
                this.fullyVisibleAt = now;
            }
            this.fullyVisibleFor = now - this.fullyVisibleAt;
            float progress = MathHelper.clamp_float((now - this.animationStart) / (float) SLIDE_MS, 0.0F, 1.0F);
            progress *= progress;
            this.visiblePortion = this.show ? progress : 1.0F - progress;
            boolean wanted = this.fullyVisibleFor < AdvancementToast.DISPLAY_TIME;
            if (wanted != this.show) {
                this.animationStart = now - (int) ((1.0F - this.visiblePortion) * SLIDE_MS);
                this.show = wanted;
            }
            this.finished = !this.show && now - this.animationStart > SLIDE_MS;
        }

        void render(Minecraft mc, int screenWidth) {
            if (this.finished) {
                return;
            }
            GL11.glPushMatrix();
            // Toast.xPos and yPos
            GL11.glTranslatef(
                screenWidth - AdvancementToast.WIDTH * this.visiblePortion,
                this.slot * AdvancementToast.HEIGHT,
                0.0F);
            this.toast.render(mc.fontRenderer, this.fullyVisibleFor);
            GL11.glPopMatrix();
        }
    }

    /** AdvancementToast. */
    static final class AdvancementToast {

        static final int DISPLAY_TIME = 5000;
        static final int WIDTH = 160;
        static final int HEIGHT = 32;
        private final Advancement advancement;
        private final ItemStack icon;

        AdvancementToast(Advancement advancement) {
            this.advancement = advancement;
            this.icon = advancement.display.icon();
        }

        boolean isChallenge() {
            return this.advancement.display.frame == Advancement.Frame.CHALLENGE;
        }

        void render(FontRenderer font, long fullyVisibleFor) {
            Advancement.Display display = this.advancement.display;
            GuiDraw.sprite("advancement", 0, 0, WIDTH, HEIGHT);
            @SuppressWarnings("unchecked")
            List<String> lines = font.listFormattedStringToWidth(I18n.format(display.title), 125);
            int titleColor = isChallenge() ? 0xFF88FF : 0xFFFF00;
            String type = I18n.format("advancements.toast." + display.frame.name);
            if (lines.size() == 1) {
                font.drawString(type, 30, 7, titleColor);
                font.drawString(lines.get(0), 30, 18, 0xFFFFFF);
            } else if (fullyVisibleFor < 1500L) {
                int alpha = MathHelper
                    .floor_float(MathHelper.clamp_float((1500L - fullyVisibleFor) / 300.0F, 0.0F, 1.0F) * 255.0F);
                drawFaded(font, type, 30, 11, titleColor, alpha);
            } else {
                int alpha = MathHelper
                    .floor_float(MathHelper.clamp_float((fullyVisibleFor - 1500L) / 300.0F, 0.0F, 1.0F) * 252.0F);
                int y = HEIGHT / 2 - lines.size() * 9 / 2;
                for (String line : lines) {
                    drawFaded(font, line, 30, y, 0xFFFFFF, alpha);
                    y += 9;
                }
            }
            GuiDraw.item(this.icon, 8, 8);
        }

        /** 1.7.10's font draws an alpha under 4 opaque: nothing then, as 26.3's ARGB under its cutoff. */
        private static void drawFaded(FontRenderer font, String s, int x, int y, int rgb, int alpha) {
            if (alpha > 4) {
                GL11.glEnable(GL11.GL_BLEND);
                font.drawString(s, x, y, alpha << 24 | rgb);
            }
        }
    }
}
