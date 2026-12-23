package com.futureold.assets;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.resources.SimpleReloadableResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.futureold.ModConfig;
import com.futureold.mixins.early.client.AccessorMinecraftAssets;

import cpw.mods.fml.common.ProgressManager;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Minecraft 26.4's files of the mod on the client: got and built at preInit, served by RemotePack (docs/remote-assets.md). */
@SideOnly(Side.CLIENT)
public final class RemoteAssets {

    static final Logger LOG = LogManager.getLogger("futureold-assets");

    private static Manifest manifest;
    private static volatile Store store;
    private static File packDir;
    private static RemotePack pack;
    private static volatile int missing;
    private static volatile Host running;
    private static boolean shown;

    private RemoteAssets() {}

    public static void preInit() {
        Minecraft mc = Minecraft.getMinecraft();
        String dev = System.getProperty("futureold.assets.dir");
        if (dev != null && !dev.isEmpty()) {
            LOG.info("Minecraft 26.4's files from {}", dev);
            addPack(new RemotePack(new File(dev)));
            return;
        }
        try (InputStream in = RemoteAssets.class.getResourceAsStream("/assets/futureold/remote.json")) {
            if (in == null) {
                LOG.warn("The mod has no remote.json: no Minecraft 26.4 files");
                return;
            }
            manifest = Manifest.read(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            LOG.error("Could not read remote.json", e);
            return;
        }
        File assets = ((AccessorMinecraftAssets) mc).futureold$assets();
        store = new Store(
            assets,
            mc.mcDataDir,
            Arrays.asList(ModConfig.assetObjectMirrors),
            Arrays.asList(ModConfig.assetJarMirrors),
            ModConfig.assetDownload,
            new Host(true));
        packDir = new File(mc.mcDataDir, "futureold/pack");
        addPack(new RemotePack(null));
        long start = System.currentTimeMillis();
        try {
            apply(AssetBuild.run(manifest, store, packDir, new Host(true)));
        } catch (RuntimeException e) {
            LOG.error("Could not get Minecraft 26.4's files", e);
            missing = manifest.files.size();
        }
        LOG.info("Minecraft 26.4's files ready in {} ms", System.currentTimeMillis() - start);
        MinecraftForge.EVENT_BUS.register(new RemoteAssets());
    }

    /** After FML's packs of the mods, so it wins over the mod's jar and vanilla; at once, as the font loads before the next reload. */
    private static void addPack(RemotePack p) {
        pack = p;
        Minecraft mc = Minecraft.getMinecraft();
        ((AccessorMinecraftAssets) mc).futureold$defaultPacks()
            .add(p);
        if (mc.getResourceManager() instanceof SimpleReloadableResourceManager) {
            ((SimpleReloadableResourceManager) mc.getResourceManager()).reloadResourcePack(p);
        }
    }

    private static void apply(AssetBuild.Result result) {
        pack.setFiles(result.files);
        missing = result.missing;
        if (result.missing > 0) {
            List<String> some = result.missingPaths.subList(0, Math.min(10, result.missing));
            LOG.warn("{} files of Minecraft 26.4 are missing, such as {}", result.missing, some);
        }
    }

    /** An asset object at hand, else downloaded if it may be; null if there is none. Any thread. */
    public static File object(String sha1, long size, boolean download) {
        Store s = store;
        if (s == null) {
            return null;
        }
        File f = s.object(sha1, size);
        return f == null && download ? s.downloadObject(sha1, size) : f;
    }

    /** Whether the mod may download (assetDownload; not in the dev game, whose files are at hand). */
    public static boolean downloads() {
        return store != null && store.downloads();
    }

    static int missing() {
        return missing;
    }

    static File drop() {
        return store == null ? null : store.drop;
    }

    /** What a retry does now, or null. */
    static String status() {
        Host h = running;
        return h == null ? null : h.status();
    }

    /** Gets and builds again off the game's thread, then reloads the resources. */
    static void retry(MissingAssetsScreen screen) {
        Host host = new Host(false);
        running = host;
        Thread t = new Thread(() -> {
            AssetBuild.Result result = null;
            try {
                result = AssetBuild.run(manifest, store, packDir, host);
            } catch (RuntimeException e) {
                LOG.error("Could not get Minecraft 26.4's files", e);
            }
            AssetBuild.Result r = result;
            Minecraft mc = Minecraft.getMinecraft();
            mc.func_152344_a(() -> {
                running = null;
                if (r != null) {
                    apply(r);
                    mc.refreshResources();
                }
                screen.retried();
            });
        }, "futureold-assets");
        t.setDaemon(true);
        t.start();
    }

    /** Once, on the first title screen, if files are missing. */
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (!shown && missing > 0 && event.gui instanceof GuiMainMenu) {
            shown = true;
            event.gui = new MissingAssetsScreen(event.gui);
        }
    }

    /** FML's loading bars, the log, and 1.7.10's files from the game's own pack. */
    private static final class Host implements AssetBuild.Host {

        private static final class Bar {

            final String title;
            final int steps;
            final ProgressManager.ProgressBar fml;
            int done;

            Bar(String title, int steps, ProgressManager.ProgressBar fml) {
                this.title = title;
                this.steps = steps;
                this.fml = fml;
            }
        }

        /** FML's bars only while the game loads. */
        private final boolean bars;
        private final Deque<Bar> stack = new ArrayDeque<>();

        Host(boolean bars) {
            this.bars = bars;
        }

        @Override
        public synchronized void begin(String title, int steps) {
            stack.push(new Bar(title, steps, bars && steps > 0 ? ProgressManager.push(title, steps) : null));
        }

        @Override
        public synchronized void step(String message) {
            Bar b = stack.peek();
            if (b != null && b.done < b.steps) {
                b.done++;
                if (b.fml != null) {
                    b.fml.step(message);
                }
            }
        }

        @Override
        public synchronized void end() {
            Bar b = stack.peek();
            if (b == null) {
                return;
            }
            while (b.done < b.steps) {
                step("");
            }
            stack.pop();
            if (b.fml != null) {
                ProgressManager.pop(b.fml);
            }
        }

        synchronized String status() {
            Bar b = stack.peek();
            return b == null ? "" : b.title + " " + b.done + "/" + b.steps;
        }

        @Override
        public void info(String message) {
            LOG.info(message);
        }

        @Override
        public void warn(String message, Throwable error) {
            LOG.warn(message, error);
        }

        @Override
        public byte[] read(String path) throws IOException {
            String own = "assets/minecraft/";
            InputStream in;
            if (path.startsWith(own)) {
                try {
                    in = Minecraft.getMinecraft().mcDefaultResourcePack
                        .getInputStream(new ResourceLocation(path.substring(own.length())));
                } catch (IOException e) {
                    in = null;
                }
            } else {
                in = Minecraft.class.getResourceAsStream("/" + path);
            }
            if (in == null) {
                return null;
            }
            try (InputStream i = in) {
                return Store.readAll(i);
            }
        }
    }
}
