package com.futureold.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.util.glu.Project;

import com.futureold.FutureOld;

/**
 * 26.4's title panorama (Panorama, CubeMap): its six faces of the ice spikes (gui/title/background/panorama_0..5,
 * from 26.4's assets) as a cube around the camera, sharp (1.7.10 blurred and smeared its own), with a perspective of
 * 85 degrees, 10 degrees down, turning 0.1 degree a tick of real time (panoramaSpeed 1), one turn shared by every
 * screen that draws it; then panorama_overlay stretched over the screen. 26.4 samples a cube map, linearly; the six
 * quads with their faces, linear and clamped, are the same picture.
 */
public final class Panorama26 {

    private static final ResourceLocation[] FACES = new ResourceLocation[6];
    private static final ResourceLocation OVERLAY = new ResourceLocation(
        FutureOld.MOD_ID,
        "textures/gui/title/background/panorama_overlay.png");
    /** Each face's corners (x, y, z, u, v), as CubeMap's vertices and CubemapTextureProvider's faces lay them. */
    private static final float[][] QUADS = {
        { -1, -1, 1, 0, 0, -1, 1, 1, 0, 1, 1, 1, 1, 1, 1, 1, -1, 1, 1, 0 },
        { 1, -1, 1, 0, 0, 1, 1, 1, 0, 1, 1, 1, -1, 1, 1, 1, -1, -1, 1, 0 },
        { 1, -1, -1, 0, 0, 1, 1, -1, 0, 1, -1, 1, -1, 1, 1, -1, -1, -1, 1, 0 },
        { -1, -1, -1, 0, 0, -1, 1, -1, 0, 1, -1, 1, 1, 1, 1, -1, -1, 1, 1, 0 },
        { -1, -1, -1, 0, 0, -1, -1, 1, 0, 1, 1, -1, 1, 1, 1, 1, -1, -1, 1, 0 },
        { -1, 1, 1, 0, 0, -1, 1, -1, 0, 1, 1, 1, -1, 1, 1, 1, 1, 1, 1, 0 } };

    static {
        for (int i = 0; i < 6; i++) {
            FACES[i] = new ResourceLocation(FutureOld.MOD_ID, "textures/gui/title/background/panorama_" + i + ".png");
        }
    }

    private static float spin;
    private static long lastFrame = -1L;

    private Panorama26() {}

    /** Panorama.extractRenderState: the turn advanced by this frame's real time, the cube, then the overlay. */
    public static void render(int width, int height) {
        long now = System.nanoTime();
        if (lastFrame >= 0L) {
            // the real time of a frame (26.4's getRealtimeDeltaTicks); a frame on another screen in between counts once
            float ticks = Math.min(now - lastFrame, 100_000_000L) / 50_000_000.0F;
            spin = MathHelper.wrapAngleTo180_float(spin + ticks * 0.1F);
        }
        lastFrame = now;
        Minecraft mc = Minecraft.getMinecraft();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        Project.gluPerspective(85.0F, (float) mc.displayWidth / (float) mc.displayHeight, 0.05F, 10.0F);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(10.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(-spin, 0.0F, 1.0F, 0.0F);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        for (int k = 0; k < 6; k++) {
            mc.getTextureManager()
                .bindTexture(FACES[k]);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            float[] q = QUADS[k];
            GL11.glBegin(GL11.GL_QUADS);
            for (int i = 0; i < 4; i++) {
                GL11.glTexCoord2f(q[i * 5 + 3], q[i * 5 + 4]);
                GL11.glVertex3f(q[i * 5], q[i * 5 + 1], q[i * 5 + 2]);
            }
            GL11.glEnd();
        }
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        // blit(panorama_overlay, 0, 0, 0, 0, width, height, 16, 128, 16, 128): the whole texture over the screen
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Menu26.stretch(OVERLAY, 0, 0, width, height, 1.0D, 1.0D, 1.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
