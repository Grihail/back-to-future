package com.futureold.assets;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Mojang's files on disk and on the net, each checked by SHA-1. */
public final class Store {

    /** Where a store tells what it does. */
    public interface Log {

        void info(String message);

        void warn(String message, Throwable error);
    }

    /** Where asset objects are downloaded from, in order: each is a folder of xx/sha1. */
    private static final String[] OBJECT_URLS = { "https://resources.download.minecraft.net/",
        "https://bmclapi2.bangbang93.com/assets/" };
    /** Where the client jar is downloaded from, only from Mojang: sha1/client.jar follows. */
    private static final String JAR_URL = "https://piston-data.mojang.com/v1/objects/";
    private static final int CONNECT_TIMEOUT = 15000, READ_TIMEOUT = 30000, ROUNDS = 2;

    /** The launcher's assets folder, or null. */
    public final File assets;
    /** What the mod downloaded: objects/xx/sha1 and jars/sha1.jar. */
    public final File own;
    /** Where a player puts the jar or objects by hand. */
    public final File drop;
    private final boolean download;
    private final Log log;

    public Store(File assets, File game, boolean download, Log log) {
        this.assets = assets;
        this.download = download;
        this.log = log;
        File shared = assets == null ? null : new File(assets, "futureold");
        // the launcher's folder may be read-only: then the game's own
        this.own = shared != null && writable(shared) ? shared : new File(game, "futureold/cache");
        this.drop = new File(game, "futureold/drop");
        drop.mkdirs();
    }

    private static boolean writable(File dir) {
        return (dir.isDirectory() || dir.mkdirs()) && dir.canWrite();
    }

    private static String sub(String sha1) {
        return "objects/" + sha1.substring(0, 2) + "/" + sha1;
    }

    /** An asset object at hand (the launcher's, downloaded, or the drop folder's), or null; size 0 is any. */
    public File object(String sha1, long size) {
        for (File f : new File[] { assets == null ? null : new File(assets, sub(sha1)), new File(own, sub(sha1)) }) {
            if (f != null && f.isFile() && (size <= 0 || f.length() == size)) {
                return f;
            }
        }
        for (File f : new File[] { new File(drop, sub(sha1)), new File(drop, sha1) }) {
            if (f.isFile() && sha1.equalsIgnoreCase(sha1(f))) {
                return keep(f, new File(own, sub(sha1)));
            }
        }
        return null;
    }

    /** Downloads an asset object; null if no address had it. */
    public File downloadObject(String sha1, long size) {
        List<String> urls = new ArrayList<>();
        for (String m : OBJECT_URLS) {
            urls.add(m + sha1.substring(0, 2) + "/" + sha1);
        }
        return fetch(urls, new File(own, sub(sha1)), sha1, size);
    }

    /** The client jar at hand (the launcher's, downloaded, or the drop folder's), or null. */
    public File jar(Manifest.Jar jar) {
        List<File> candidates = new ArrayList<>();
        List<File> roots = new ArrayList<>();
        if (assets != null) {
            roots.add(
                assets.getAbsoluteFile()
                    .getParentFile());
        }
        roots.add(officialLauncher());
        for (File root : roots) {
            candidates.add(new File(root, "versions/" + jar.version + "/" + jar.version + ".jar"));
            // Prism and MultiMC
            candidates.add(
                new File(
                    root,
                    "libraries/com/mojang/minecraft/" + jar.version + "/minecraft-" + jar.version + "-client.jar"));
        }
        File own = new File(this.own, "jars/" + jar.sha1 + ".jar");
        candidates.add(own);
        for (File f : candidates) {
            if (isJar(f, jar)) {
                return f;
            }
        }
        File[] dropped = drop.listFiles();
        if (dropped != null) {
            for (File f : dropped) {
                if (f.getName()
                    .toLowerCase(java.util.Locale.ROOT)
                    .endsWith(".jar") && isJar(f, jar)) {
                    return keep(f, own);
                }
            }
        }
        return null;
    }

    private static boolean isJar(File f, Manifest.Jar jar) {
        return f.isFile() && (jar.size <= 0 || f.length() == jar.size) && jar.sha1.equalsIgnoreCase(sha1(f));
    }

    /** Downloads the client jar from Mojang; null if it could not. */
    public File downloadJar(Manifest.Jar jar) {
        return fetch(
            Collections.singletonList(JAR_URL + jar.sha1 + "/client.jar"),
            new File(own, "jars/" + jar.sha1 + ".jar"),
            jar.sha1,
            jar.size);
    }

    /** The official launcher's folder, whichever launcher runs the game. */
    private static File officialLauncher() {
        String os = System.getProperty("os.name", "")
            .toLowerCase(java.util.Locale.ROOT);
        String home = System.getProperty("user.home", ".");
        String appData = System.getenv("APPDATA");
        if (os.contains("win") && !os.contains("darwin")) {
            return new File(appData == null ? home : appData, ".minecraft");
        }
        return new File(home, os.contains("mac") ? "Library/Application Support/minecraft" : ".minecraft");
    }

    public boolean downloads() {
        return download;
    }

    /** A checked file copied into the store; the file itself if it cannot be. */
    private File keep(File from, File to) {
        File part = part(to);
        try {
            to.getParentFile()
                .mkdirs();
            Files.copy(from.toPath(), part.toPath(), StandardCopyOption.REPLACE_EXISTING);
            move(part, to);
            return to;
        } catch (IOException e) {
            part.delete();
            log.warn("Could not copy " + from + " to " + to, e);
            return from;
        }
    }

    private File fetch(List<String> urls, File to, String sha1, long size) {
        if (!download) {
            return null;
        }
        to.getParentFile()
            .mkdirs();
        for (int round = 0; round < ROUNDS; round++) {
            for (String url : urls) {
                File part = part(to);
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(CONNECT_TIMEOUT);
                    c.setReadTimeout(READ_TIMEOUT);
                    c.setRequestProperty("User-Agent", "BackToFuture");
                    int code = c.getResponseCode();
                    if (code != 200) {
                        c.disconnect();
                        log.info("HTTP " + code + " from " + url);
                        continue;
                    }
                    MessageDigest digest = MessageDigest.getInstance("SHA-1");
                    long got = 0;
                    try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                        byte[] buf = new byte[65536];
                        for (int n; (n = in.read(buf)) > 0;) {
                            out.write(buf, 0, n);
                            digest.update(buf, 0, n);
                            got += n;
                        }
                    }
                    if ((size > 0 && got != size) || !sha1.equalsIgnoreCase(hex(digest.digest()))) {
                        part.delete();
                        log.info("Wrong file from " + url);
                        continue;
                    }
                    move(part, to);
                    return to;
                } catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
                    part.delete();
                    log.info("Could not download " + url + ": " + e);
                }
            }
        }
        return null;
    }

    private static File part(File to) {
        return new File(to.getPath() + "." + Long.toHexString(System.nanoTime()) + ".part");
    }

    /** Puts a finished file in place at once, so nobody reads half of it. */
    static void move(File from, File to) throws IOException {
        try {
            Files.move(
                from.toPath(),
                to.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | UnsupportedOperationException e) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Writes a file through a part file. */
    static void write(File to, byte[] bytes) throws IOException {
        to.getParentFile()
            .mkdirs();
        File part = part(to);
        try (OutputStream out = new FileOutputStream(part)) {
            out.write(bytes);
        } catch (IOException e) {
            part.delete();
            throw e;
        }
        move(part, to);
    }

    public static String sha1(File f) {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0;) {
                digest.update(buf, 0, n);
            }
            return hex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            return "";
        }
    }

    public static String sha1(byte[] bytes) {
        try {
            return hex(
                MessageDigest.getInstance("SHA-1")
                    .digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) {
            s.append(Character.forDigit(x >> 4 & 15, 16))
                .append(Character.forDigit(x & 15, 16));
        }
        return s.toString();
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        for (int n; (n = in.read(buf)) > 0;) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    public static byte[] readAll(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return readAll(in);
        }
    }
}
