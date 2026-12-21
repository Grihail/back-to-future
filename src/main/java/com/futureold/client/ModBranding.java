package com.futureold.client;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;

import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.GuiScreenEvent;

import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.Display;

import com.futureold.ModConfig;
import com.futureold.Tags;
import com.google.common.collect.ImmutableList;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** The mod's name and version among FML's brandings on the title screen, and its icon on the game's window. */
public final class ModBranding {

    private static final String LINE = "Back to Future " + Tags.VERSION;

    /** The window's and the taskbar's icon from the mod's pack.png. */
    public static void setWindowIcon() {
        if (!ModConfig.windowIcon) {
            return;
        }
        try (InputStream in = ownPackPng()) {
            BufferedImage source = ImageIO.read(in);
            int[] sizes = { 16, 32, 48, 64, 128, 256 };
            ByteBuffer[] icons = new ByteBuffer[sizes.length];
            for (int i = 0; i < sizes.length; i++) {
                icons[i] = rgba(scaled(source, sizes[i]));
            }
            Display.setIcon(icons);
        } catch (Exception e) {
            LogManager.getLogger("futureold")
                .warn("Could not set the window's icon", e);
        }
    }

    /** The mod's own pack.png: "/pack.png" on the classpath is whichever mod's comes first. */
    private static InputStream ownPackPng() throws java.io.IOException {
        File source = Loader.instance()
            .getIndexedModList()
            .get(com.futureold.FutureOld.MOD_ID)
            .getSource();
        if (source.isDirectory()) {
            return new java.io.FileInputStream(new File(source, "pack.png"));
        }
        ZipFile zip = new ZipFile(source);
        ZipEntry entry = zip.getEntry("pack.png");
        if (entry == null) {
            zip.close();
            throw new java.io.FileNotFoundException("pack.png in " + source);
        }
        byte[] bytes = new byte[(int) entry.getSize()];
        try (java.io.DataInputStream in = new java.io.DataInputStream(zip.getInputStream(entry))) {
            in.readFully(bytes);
        } finally {
            zip.close();
        }
        return new java.io.ByteArrayInputStream(bytes);
    }

    private static BufferedImage scaled(BufferedImage source, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, size, size, null);
        g.dispose();
        return out;
    }

    private static ByteBuffer rgba(BufferedImage image) {
        int[] argb = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        ByteBuffer buf = ByteBuffer.allocateDirect(argb.length * 4);
        for (int c : argb) {
            buf.put((byte) (c >> 16))
                .put((byte) (c >> 8))
                .put((byte) c)
                .put((byte) (c >>> 24));
        }
        buf.flip();
        return buf;
    }

    /** Before the title screen opens, so both 1.7.10's and 26.4's title screens show it. */
    @SubscribeEvent
    public void onTitle(GuiScreenEvent.InitGuiEvent.Pre event) {
        if (event.gui instanceof GuiMainMenu) {
            addLine();
        }
    }

    /** The line goes just above "N mods loaded", the last of FML's lines. */
    private static void addLine() {
        try {
            Field all = FMLCommonHandler.class.getDeclaredField("brandings");
            all.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<String> lines = (List<String>) all.get(FMLCommonHandler.instance());
            if (lines == null || lines.contains(LINE)) {
                return;
            }
            List<String> out = new ArrayList<>(lines);
            out.add(Math.max(0, out.size() - 1), LINE);
            all.set(FMLCommonHandler.instance(), ImmutableList.copyOf(out));
            Field noMc = FMLCommonHandler.class.getDeclaredField("brandingsNoMC");
            noMc.setAccessible(true);
            noMc.set(FMLCommonHandler.instance(), ImmutableList.copyOf(out.subList(1, out.size())));
        } catch (ReflectiveOperationException e) {
            LogManager.getLogger("futureold")
                .warn("Could not add the mod to FML's brandings", e);
        }
    }
}
