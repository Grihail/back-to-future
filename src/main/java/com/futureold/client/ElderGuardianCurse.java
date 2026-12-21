package com.futureold.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.futureold.FutureOld;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Elder guardian curse: its ghost swings before the eyes for 30 ticks, with the curse sound. */
public final class ElderGuardianCurse {

    private static final int LIFETIME = 30;
    private static final List<int[]> AGES = new ArrayList<>();
    private static ModelGuardian model;

    private ElderGuardianCurse() {}

    /** The game event GUARDIAN_ELDER_EFFECT (the client's thread). */
    public static void start(boolean sound) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        AGES.add(new int[] { 0 });
        if (sound) {
            mc.theWorld.playSound(
                mc.thePlayer.posX,
                mc.thePlayer.posY,
                mc.thePlayer.posZ,
                FutureOld.MOD_ID + ":entity.elder_guardian.curse",
                1.0F,
                1.0F,
                false);
        }
    }

    /** Particle.tick: gone when its age passes its lifetime. */
    public static final class Ticks {

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getMinecraft()
                .isGamePaused()) {
                return;
            }
            for (Iterator<int[]> it = AGES.iterator(); it.hasNext();) {
                int[] age = it.next();
                if (age[0]++ >= LIFETIME) {
                    it.remove();
                }
            }
            if (Minecraft.getMinecraft().theWorld == null) {
                AGES.clear();
            }
        }

        @SubscribeEvent
        public void onRender(RenderWorldLastEvent event) {
            if (AGES.isEmpty()) {
                return;
            }
            if (model == null) {
                model = new ModelGuardian(true);
            }
            Minecraft mc = Minecraft.getMinecraft();
            Entity view = mc.renderViewEntity;
            if (view == null) {
                return;
            }
            // entity lighting of the world (set while the matrix holds the camera's turn)
            RenderHelper.enableStandardItemLighting();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPushMatrix();
            mc.getTextureManager()
                .bindTexture(RenderGuardian.GUARDIAN_ELDER_LOCATION);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
            GL11.glDepthMask(true);
            float lx = OpenGlHelper.lastBrightnessX;
            float ly = OpenGlHelper.lastBrightnessY;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
            for (int[] age : AGES) {
                // ElderGuardianParticleRenderState.fromParticle
                float ageScale = (age[0] + event.partialTicks) / LIFETIME;
                float alpha = 0.05F + 0.5F * (float) Math.sin(ageScale * Math.PI);
                GL11.glLoadIdentity();
                GL11.glRotatef(60.0F - 150.0F * ageScale, 1.0F, 0.0F, 0.0F);
                GL11.glScalef(0.42553192F, -0.42553192F, -0.42553192F);
                GL11.glTranslatef(0.0F, -0.56F, 3.5F);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, alpha);
                model.renderDefault(0.0625F);
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
            GL11.glDisable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glPopMatrix();
            RenderHelper.disableStandardItemLighting();
        }
    }
}
