package com.futureold.client;

import java.util.Random;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;
import com.futureold.block.BlockMilk;
import com.futureold.entity.EntityModBoat;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** Air bar as in 26.3: stays until the air is full, with empty bubbles that pop. */
public final class AirBubbles {

    private static final ResourceLocation EMPTY = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/gui/hud/air_empty.png");

    private static final int MAX = 300;

    private final Random random = new Random();
    private int lastBubblePopSoundPlayed;

    /** After the others' handlers: one that has hidden the bar, or drawn its own, has cancelled it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onAir(RenderGameOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer p = mc.thePlayer;
        if (event.type != RenderGameOverlayEvent.ElementType.AIR || p == null) {
            return;
        }
        event.setCanceled(true);
        int air = MathHelper.clamp_int(p.getAir(), 0, MAX);
        boolean underWater = !EntityModBoat.eyesInDryBoat(p)
            && (p.isInsideOfMaterial(Material.water) || BlockMilk.eyesIn(p));
        if (underWater || air < MAX) {
            draw(mc, p, event, air, underWater);
        }
        // renderAir returns at a cancelled Pre: those who draw after the bar still get their event
        MinecraftForge.EVENT_BUS
            .post(new RenderGameOverlayEvent.Post(event, RenderGameOverlayEvent.ElementType.AIR));
    }

    private void draw(Minecraft mc, EntityPlayer p, RenderGameOverlayEvent event, int air, boolean underWater) {
        int full = bubble(air, -2);
        int popping = bubble(air, 0);
        int empty = 10 - bubble(air, air != 0 && underWater ? 1 : 0);
        if (!underWater) {
            this.lastBubblePopSoundPlayed = 0;
        }
        int right = event.resolution.getScaledWidth() / 2 + 91;
        int top = event.resolution.getScaledHeight() - GuiIngameForge.right_height;
        int tick = mc.ingameGUI.getUpdateCounter();
        this.random.setSeed(tick * 312871L);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager()
            .bindTexture(Gui.icons);
        for (int i = 1; i <= full; i++) {
            mc.ingameGUI.drawTexturedModalRect(right - (i - 1) * 8 - 9, top, 16, 18, 9, 9);
        }
        boolean pops = full != popping && underWater;
        if (pops) {
            mc.ingameGUI.drawTexturedModalRect(right - (popping - 1) * 8 - 9, top, 25, 18, 9, 9);
            pop(mc, p, popping, empty);
        }
        mc.getTextureManager()
            .bindTexture(EMPTY);
        for (int i = Math.max(full, 10 - empty) + 1; i <= 10; i++) {
            if (pops && i == popping) {
                continue;
            }
            int wobble = empty == 10 && tick % 2 == 0 ? this.random.nextInt(2) : 0;
            Gui.func_146110_a(right - (i - 1) * 8 - 9, top + wobble, 0.0F, 0.0F, 9, 9, 9.0F, 9.0F);
        }
        mc.getTextureManager()
            .bindTexture(Gui.icons);
        GL11.glDisable(GL11.GL_BLEND);
        GuiIngameForge.right_height += 10;
    }

    /** playAirBubblePoppedSound: once a bubble. */
    private void pop(Minecraft mc, EntityPlayer p, int bubble, int empty) {
        if (this.lastBubblePopSoundPlayed == bubble) {
            return;
        }
        float volume = 0.5F + 0.1F * Math.max(0, empty - 3 + 1);
        float pitch = 1.0F + 0.1F * Math.max(0, empty - 5 + 1);
        mc.theWorld.playSound(p.posX, p.posY, p.posZ, FutureOld.MOD_ID + ":ui.hud.bubble_pop", volume, pitch, false);
        this.lastBubblePopSoundPlayed = bubble;
    }

    /** getCurrentAirSupplyBubble. */
    private static int bubble(int air, int offset) {
        return MathHelper.ceiling_float_int((float) ((air + offset) * 10) / MAX);
    }
}
