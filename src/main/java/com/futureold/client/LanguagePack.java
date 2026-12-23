package com.futureold.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.LanguageManager;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.client.resources.SimpleReloadableResourceManager;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.IMetadataSerializer;
import net.minecraft.util.ResourceLocation;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.futureold.FutureOld;
import com.futureold.assets.Languages;
import com.futureold.assets.RemoteAssets;
import com.futureold.assets.Store;
import com.futureold.mixins.early.client.AccessorMinecraftAssets;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** 26.4's languages but English: the chosen one's file is downloaded when it is needed and made into 1.7.10's lang files (assets/Languages). */
public final class LanguagePack implements IResourcePack {

    private static final Logger LOG = LogManager.getLogger("futureold-languages");
    private static final String ROOT = "/assets/futureold/languages/";
    private static final String PREFIX = "lang/", SUFFIX = ".lang";
    private static final Set<String> DOMAINS = Collections
        .unmodifiableSet(new HashSet<>(Arrays.asList("minecraft", FutureOld.MOD_ID)));
    /** How long the game waits for a download, in ms: then it goes on and takes the language when it comes. */
    private static final long WAIT = 8000;
    /** No new try this long after a failed one, in ms. */
    private static final long PAUSE = 30000;

    /** The languages by 1.7.10's codes (Languages.all). */
    private final JsonObject languages;
    /** The language built last: its code, its files by domain and whether 26.4's file was at hand. */
    private String code;
    private Map<String, byte[]> built;
    private boolean whole;
    /** The language being downloaded, and the one whose download failed: the game does not wait for it again. */
    private String loading, failed;
    private long failedAt;

    private LanguagePack(JsonObject languages) {
        this.languages = languages;
    }

    private static Languages languages() throws IOException {
        return new Languages(name -> LanguagePack.class.getResourceAsStream(ROOT + name));
    }

    /** Joins the game's packs; the language and the list of languages are read anew, as the game takes the text's direction from it before the next reload. */
    public static void preInit() {
        Minecraft mc = Minecraft.getMinecraft();
        LanguagePack pack;
        try {
            pack = new LanguagePack(languages().all());
        } catch (IOException e) {
            LOG.error("Could not read the languages", e);
            return;
        }
        List<Object> defaults = ((AccessorMinecraftAssets) mc).futureold$defaultPacks();
        defaults.add(pack);
        if (!(mc.getResourceManager() instanceof SimpleReloadableResourceManager)) {
            return;
        }
        ((SimpleReloadableResourceManager) mc.getResourceManager()).reloadResourcePack(pack);
        List<IResourcePack> packs = new ArrayList<>();
        for (Object p : defaults) {
            packs.add((IResourcePack) p);
        }
        for (Object e : mc.getResourcePackRepository()
            .getRepositoryEntries()) {
            packs.add(((ResourcePackRepository.Entry) e).getResourcePack());
        }
        LanguageManager languages = mc.getLanguageManager();
        languages.parseLanguageMetadata(packs);
        languages.onResourceManagerReload(mc.getResourceManager());
    }

    /** The code of a lang file of the pack, or null. */
    private String code(ResourceLocation location) {
        String path = location.getResourcePath();
        if (!DOMAINS.contains(location.getResourceDomain()) || !path.startsWith(PREFIX) || !path.endsWith(SUFFIX)) {
            return null;
        }
        String c = path.substring(PREFIX.length(), path.length() - SUFFIX.length());
        return languages.has(c) ? c : null;
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        String c = code(location);
        if (c == null) {
            throw new FileNotFoundException(location.toString());
        }
        return new ByteArrayInputStream(files(c).get(location.getResourceDomain()));
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return code(location) != null;
    }

    private synchronized Map<String, byte[]> files(String c) throws IOException {
        if (c.equals(code) && whole) {
            return built;
        }
        JsonObject row = languages.getAsJsonObject(c);
        String sha1 = row.get("obj")
            .getAsString();
        long size = row.get("size")
            .getAsLong();
        File file = RemoteAssets.object(sha1, size, false);
        // Other mods may read any language: only the game's own is worth a download
        if (file == null && c.equals(Minecraft.getMinecraft().gameSettings.language) && RemoteAssets.downloads()) {
            file = download(c, sha1, size);
        }
        code = null;
        whole = file != null;
        try {
            built = languages().build(c, whole ? Store.readAll(file) : null);
        } catch (IOException | RuntimeException e) {
            LOG.error("Could not make the language " + c + " from " + file, e);
            whole = false;
            built = languages().build(c, null);
        }
        code = c;
        return built;
    }

    /** Downloads off the game's thread and waits a little; a file that comes later reloads the language. */
    private File download(String c, String sha1, long size) {
        if (c.equals(loading) || c.equals(failed) && System.currentTimeMillis() - failedAt < PAUSE) {
            return null;
        }
        loading = c;
        LOG.info("Downloading Minecraft 26.4's language {}", c);
        // Set by whoever comes first: the game that waited enough, or the download that ended
        AtomicBoolean late = new AtomicBoolean();
        FutureTask<File> task = new FutureTask<>(() -> RemoteAssets.object(sha1, size, true));
        Thread t = new Thread(() -> {
            task.run();
            if (!late.compareAndSet(false, true)) {
                Minecraft.getMinecraft()
                    .func_152344_a(() -> arrived(c, result(task)));
            }
        }, "futureold-language");
        t.setDaemon(true);
        t.start();
        if (!c.equals(failed)) {
            try {
                task.get(WAIT, TimeUnit.MILLISECONDS);
            } catch (TimeoutException | ExecutionException e) {
                LOG.debug("The language is not here yet", e);
            } catch (InterruptedException e) {
                Thread.currentThread()
                    .interrupt();
            }
        }
        if (!task.isDone() && late.compareAndSet(false, true)) {
            return null;
        }
        return ended(c, result(task));
    }

    private static File result(FutureTask<File> task) {
        try {
            return task.get();
        } catch (InterruptedException | ExecutionException e) {
            LOG.warn("Could not download the language", e);
            return null;
        }
    }

    private File ended(String c, File file) {
        if (c.equals(loading)) {
            loading = null;
        }
        failed = file == null ? c : null;
        if (file == null) {
            failedAt = System.currentTimeMillis();
            LOG.warn("No Minecraft 26.4 language {}: only the mod's own texts are in it, the rest is English", c);
        }
        return file;
    }

    /** A late download (the game's thread): the texts are read again, and an open menu is laid out with them. */
    private void arrived(String c, File file) {
        synchronized (this) {
            ended(c, file);
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (file == null || !c.equals(mc.gameSettings.language)) {
            return;
        }
        mc.getLanguageManager()
            .onResourceManagerReload(mc.getResourceManager());
        // In a world a screen may hold what the player types
        if (mc.currentScreen != null && mc.theWorld == null) {
            ScaledResolution size = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
            mc.currentScreen.setWorldAndResolution(mc, size.getScaledWidth(), size.getScaledHeight());
        }
    }

    @Override
    public Set<String> getResourceDomains() {
        return DOMAINS;
    }

    /** The languages 1.7.10's list lacks. */
    @Override
    public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String section) throws IOException {
        if (!"language".equals(section)) {
            return null;
        }
        JsonObject names = new JsonObject();
        for (Map.Entry<String, JsonElement> e : languages.entrySet()) {
            JsonObject row = e.getValue()
                .getAsJsonObject();
            if (row.has("name")) {
                JsonObject named = new JsonObject();
                for (String k : new String[] { "name", "region", "bidirectional" }) {
                    named.add(k, row.get(k));
                }
                names.add(e.getKey(), named);
            }
        }
        JsonObject json = new JsonObject();
        json.add(section, names);
        return serializer.parseMetadataSection(section, json);
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        try (InputStream in = ModBranding.ownPackPng()) {
            return ImageIO.read(in);
        }
    }

    @Override
    public String getPackName() {
        return "Back to Future: languages";
    }
}
