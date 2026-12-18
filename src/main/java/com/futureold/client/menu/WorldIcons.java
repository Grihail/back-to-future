package com.futureold.client.menu;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.DimensionManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.futureold.FutureOld;
import com.futureold.ModConfig;
import com.futureold.mixins.early.client.AccessorRenderGlobalTerrain;

import cpw.mods.fml.common.Loader;

/**
 * A world's icon, as 26.4 makes and shows it. GameRenderer.tryTakeScreenshotIfNeeded: in a single-player world
 * without icon.png, once a second, when more than 10 sections were drawn and none waits to be built, the frame just
 * after the world (before the hand's overlay and the HUD: EntityRenderer.renderWorld) is cut to its middle square,
 * scaled to 64 by 64 and written to the world's icon.png off the render thread. FaviconTexture.forWorld: the list
 * shows icon.png when it is 64 by 64, else misc/unknown_server.
 */
public final class WorldIcons {

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "futureold world icon");
        t.setDaemon(true);
        return t;
    });

    private static String world;
    private static boolean hasWorldScreenshot;
    private static long lastScreenshotAttempt;
    private static Boolean angelica;

    private WorldIcons() {}

    /** After EntityRenderer.renderWorld (MixinEntityRendererWorldIcon). */
    public static void afterWorld() {
        if (!ModConfig.modernInterface) {
            return; // 1.7.10's world list shows no icons
        }
        Minecraft mc = Minecraft.getMinecraft();
        IntegratedServer server = mc.getIntegratedServer();
        if (server == null || !mc.isSingleplayer() || mc.theWorld == null) {
            world = null;
            return;
        }
        String folder = server.getFolderName();
        if (!folder.equals(world)) {
            // GameRenderer.resetData on a new level
            world = folder;
            hasWorldScreenshot = false;
            lastScreenshotAttempt = 0L;
        }
        if (hasWorldScreenshot) {
            return;
        }
        long time = Minecraft.getSystemTime();
        if (time - lastScreenshotAttempt < 1000L) {
            return;
        }
        lastScreenshotAttempt = time;
        if (!server.isServerRunning()) {
            return;
        }
        File dir = DimensionManager.getCurrentSaveRootDirectory();
        if (dir == null) {
            dir = new File(new File(mc.mcDataDir, "saves"), folder);
        }
        File icon = new File(dir, "icon.png");
        if (icon.isFile()) {
            hasWorldScreenshot = true;
        } else if (terrainDone()) {
            take(mc, icon);
        }
    }

    /** countRenderedSections() > 10 && hasRenderedAllSections(), of 1.7.10's renderers or Angelica's. */
    private static boolean terrainDone() {
        if (angelica == null) {
            angelica = Loader.isModLoaded("angelica");
        }
        if (angelica) {
            try {
                return com.futureold.compat.angelica.TerrainStatus.done();
            } catch (LinkageError e) {
                // another Angelica than the one built against: no icons rather than a crash every frame
                hasWorldScreenshot = true;
                return false;
            }
        }
        AccessorRenderGlobalTerrain r = (AccessorRenderGlobalTerrain) Minecraft.getMinecraft().renderGlobal;
        return r.futureold$renderersBeingRendered() > 10 && r.futureold$worldRenderersToUpdate()
            .isEmpty();
    }

    /** takeAutoScreenshot: the middle square of the frame, 64 by 64. */
    private static void take(Minecraft mc, File file) {
        int w = mc.displayWidth, h = mc.displayHeight;
        int x = 0, y = 0;
        if (w > h) {
            x = (w - h) / 2;
            w = h;
        } else {
            y = (h - w) / 2;
            h = w;
        }
        if (w <= 0) {
            return;
        }
        IntBuffer pixels = ByteBuffer.allocateDirect(w * h * 4)
            .order(ByteOrder.nativeOrder())
            .asIntBuffer();
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glReadPixels(x, y, w, h, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        int[] argb = new int[w * h];
        pixels.get(argb);
        final int size = w;
        IO.execute(() -> {
            try {
                BufferedImage shot = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
                for (int row = 0; row < size; row++) {
                    // GL's rows go up
                    shot.setRGB(0, size - 1 - row, size, 1, argb, row * size, size);
                }
                BufferedImage scaled = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = scaled.createGraphics();
                g.drawImage(shot.getScaledInstance(64, 64, Image.SCALE_AREA_AVERAGING), 0, 0, null);
                g.dispose();
                ImageIO.write(scaled, "png", file);
            } catch (Exception e) {
                FutureOld.LOGGER.warn("Couldn't save auto screenshot", e);
            }
        });
    }

    /**
     * FaviconTexture.forWorld and its load: the world's icon.png as a texture, or null (none, or not 64 by 64: the
     * list then shows misc/unknown_server).
     */
    static ResourceLocation load(String levelId) {
        Minecraft mc = Minecraft.getMinecraft();
        File file = new File(new File(new File(mc.mcDataDir, "saves"), levelId), "icon.png");
        if (!file.isFile()) {
            return null;
        }
        try {
            BufferedImage img = ImageIO.read(file);
            if (img == null) {
                return null;
            }
            if (img.getWidth() != 64 || img.getHeight() != 64) {
                FutureOld.LOGGER.warn(
                    "Invalid icon for world {}: Icon must be 64x64, but was {}x{}",
                    levelId,
                    img.getWidth(),
                    img.getHeight());
                return null;
            }
            return mc.getTextureManager()
                .getDynamicTextureLocation("futureold_world_icon", new DynamicTexture(img));
        } catch (Exception e) {
            FutureOld.LOGGER.error("Invalid icon for world {}", levelId, e);
            return null;
        }
    }

    static void release(ResourceLocation icon) {
        if (icon != null) {
            Minecraft.getMinecraft()
                .getTextureManager()
                .deleteTexture(icon);
        }
    }
}
