package com.futureold.client;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.util.glu.Project;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Totem flying before the eyes after it saves the player. */
public final class TotemActivation {

    public static final int ANIMATION_LENGTH = 40;
    private static final Random RANDOM = new Random();

    private static ItemStack item;
    private static int ticks;
    private static float offX;
    private static float offY;

    private TotemActivation() {}

    /** activate: from the client's thread. */
    public static void display(ItemStack stack) {
        item = stack.copy();
        ticks = ANIMATION_LENGTH;
        offX = RANDOM.nextFloat() * 2.0F - 1.0F;
        offY = RANDOM.nextFloat() * 2.0F - 1.0F;
    }

    public static final class Events {

        /** ItemActivation.tick: with the game's ticks (not while paused); gone with the world. */
        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getMinecraft();
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            if (mc.theWorld == null) {
                item = null;
                ticks = 0;
                return;
            }
            if (mc.isGamePaused()) {
                return;
            }
            if (ticks > 0) {
                ticks--;
                if (ticks == 0) {
                    item = null;
                }
            }
        }

        @SubscribeEvent
        public void onOverlay(RenderGameOverlayEvent.Pre event) {
            if (event.type != RenderGameOverlayEvent.ElementType.ALL || item == null || ticks <= 0) {
                return;
            }
            render(event.partialTicks);
        }
    }

    private static void render(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        int tick = ANIMATION_LENGTH - ticks;
        float scale = (tick + partialTicks) / ANIMATION_LENGTH;
        float ts = scale * scale;
        float tc = scale * ts;
        float smoothScale = 10.25F * tc * ts - 24.95F * ts * ts + 25.5F * tc - 13.8F * ts + 4.0F * scale;
        float piScale = smoothScale * (float) Math.PI;
        float aspectRatio = (float) mc.displayWidth / mc.displayHeight;
        float x = offX * 0.3F * aspectRatio;
        float y = offY * 0.3F;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        Project.gluPerspective(70.0F, aspectRatio, 0.05F, mc.gameSettings.renderDistanceChunks * 16 * 2.0F);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        float swing = Math.abs(MathHelper.sin(piScale * 2.0F));
        GL11.glTranslatef(x * swing, y * swing, -10.0F + 9.0F * MathHelper.sin(piScale));
        GL11.glScalef(0.8F, 0.8F, 0.8F);
        GL11.glRotatef(900.0F * Math.abs(MathHelper.sin(piScale)), 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(6.0F * MathHelper.cos(scale * 8.0F), 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(6.0F * MathHelper.cos(scale * 8.0F), 0.0F, 0.0F, 1.0F);
        // Lighting.Entry.ITEMS_3D, full bright
        RenderHelper.enableStandardItemLighting();
        float lx = OpenGlHelper.lastBrightnessX;
        float ly = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        ArchaeologyRender.fixed(item);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
        RenderHelper.disableStandardItemLighting();
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopAttrib();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
