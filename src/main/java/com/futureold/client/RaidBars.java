package com.futureold.client;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.network.SignNet;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Raid boss bars drawn as 26.3's boss overlay, below vanilla's boss bar. */
public final class RaidBars {

    private static final ResourceLocation BACKGROUND = sprite("red_background");
    private static final ResourceLocation PROGRESS = sprite("red_progress");
    private static final ResourceLocation NOTCHED_BACKGROUND = sprite("notched_10_background");
    private static final ResourceLocation NOTCHED_PROGRESS = sprite("notched_10_progress");
    private static final Map<UUID, Bar> BARS = new LinkedHashMap<>();

    private static ResourceLocation sprite(String name) {
        return new ResourceLocation(FutureOld.MOD_ID, "textures/gui/boss_bar/" + name + ".png");
    }

    /** LerpingBossEvent. */
    private static final class Bar {

        IChatComponent name;
        float progress;
        float targetPercent;
        long setTime;

        float getProgress() {
            long timeSinceSet = Minecraft.getSystemTime() - this.setTime;
            float lerp = Math.min(Math.max(timeSinceSet / 100.0F, 0.0F), 1.0F);
            return this.progress + lerp * (this.targetPercent - this.progress);
        }

        void setProgress(float progress) {
            this.progress = getProgress();
            this.targetPercent = progress;
            this.setTime = Minecraft.getSystemTime();
        }
    }

    /** The packet's operation (client thread). */
    public static void update(SignNet.RaidBar m) {
        UUID id = new UUID(m.most, m.least);
        switch (m.op) {
            case SignNet.RaidBar.ADD: {
                Bar bar = new Bar();
                bar.name = IChatComponent.Serializer.func_150699_a(m.name);
                bar.progress = m.progress;
                bar.targetPercent = m.progress;
                bar.setTime = Minecraft.getSystemTime();
                BARS.put(id, bar);
                break;
            }
            case SignNet.RaidBar.REMOVE:
                BARS.remove(id);
                break;
            case SignNet.RaidBar.PROGRESS: {
                Bar bar = BARS.get(id);
                if (bar != null) {
                    bar.setProgress(m.progress);
                }
                break;
            }
            case SignNet.RaidBar.NAME: {
                Bar bar = BARS.get(id);
                if (bar != null) {
                    bar.name = IChatComponent.Serializer.func_150699_a(m.name);
                }
                break;
            }
            default:
                break;
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && Minecraft.getMinecraft().theWorld == null && !BARS.isEmpty()) {
            BARS.clear();
        }
    }

    @SubscribeEvent
    public void onOverlayPost(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.BOSSHEALTH || BARS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRenderer;
        int screenWidth = event.resolution.getScaledWidth();
        int screenHeight = event.resolution.getScaledHeight();
        int yOffset = 12;
        if (BossStatus.bossName != null && BossStatus.statusBarTime > 0) {
            yOffset += 19;
        }
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        for (Iterator<Bar> it = BARS.values()
            .iterator(); it.hasNext();) {
            Bar bar = it.next();
            int xLeft = screenWidth / 2 - 91;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            draw(mc, BACKGROUND, xLeft, yOffset, 182);
            draw(mc, NOTCHED_BACKGROUND, xLeft, yOffset, 182);
            int width = (int) Math.floor(Math.min(Math.max(bar.getProgress(), 0.0F), 1.0F) * 182.0F);
            if (width > 0) {
                draw(mc, PROGRESS, xLeft, yOffset, width);
                draw(mc, NOTCHED_PROGRESS, xLeft, yOffset, width);
            }
            String msg = bar.name == null ? "" : bar.name.getFormattedText();
            font.drawStringWithShadow(msg, screenWidth / 2 - font.getStringWidth(msg) / 2, yOffset - 9, 0xFFFFFF);
            yOffset += 10 + 9;
            if (yOffset >= screenHeight / 3) {
                break;
            }
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager()
            .bindTexture(Gui.icons);
    }

    /** blitSprite of a 182 by 5 sprite, its left part of the width. */
    private static void draw(Minecraft mc, ResourceLocation sprite, int x, int y, int width) {
        mc.getTextureManager()
            .bindTexture(sprite);
        Gui.func_146110_a(x, y, 0.0F, 0.0F, width, 5, 182.0F, 5.0F);
    }
}
