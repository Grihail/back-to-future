package com.futureold.assets;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/** Gets what remote.json needs and builds its files into the pack folder; only what changed since built.json. */
public final class AssetBuild {

    /** What the game gives a build: 1.7.10's files, the progress bars, the log. */
    public interface Host extends Store.Log, Unifont.Old {

        /** A bar of so many steps inside the current one. */
        void begin(String title, int steps);

        /** One step done; steps past the bar's are dropped (called from any thread). */
        void step(String message);

        /** The current bar ends, its steps left made. */
        void end();
    }

    /** Files of the pack by path, how many of remote.json's are not there, and whether 26.4's client jar was needed and not found. */
    public static final class Result {

        public final Map<String, File> files;
        public final int missing;
        public final List<String> missingPaths;
        public final boolean noJar;

        Result(Map<String, File> files, List<String> missingPaths, boolean noJar) {
            this.files = files;
            this.missing = missingPaths.size();
            this.missingPaths = missingPaths;
            this.noJar = noJar;
        }
    }

    /** Raised when the way files are built changes, so all of them are built again. */
    private static final String BUILDER = "1";
    private static final String UNIFONT = "#unifont";
    private static final String META = ".mcmeta";
    private static final int DOWNLOADS = 6;

    private final Manifest manifest;
    private final Store store;
    private final File pack;
    private final Host host;

    private AssetBuild(Manifest manifest, Store store, File pack, Host host) {
        this.manifest = manifest;
        this.store = store;
        this.pack = pack;
        this.host = host;
    }

    public static Result run(Manifest manifest, Store store, File pack, Host host) {
        return new AssetBuild(manifest, store, pack, host).run();
    }

    private Result run() {
        host.begin("Back to Future: Minecraft " + (manifest.jar == null ? "" : manifest.jar.version), 3);
        try {
            host.step("Checking");
            Map<String, String> built = readBuilt();
            Map<String, String> recipes = new LinkedHashMap<>();
            List<String> pending = new ArrayList<>();
            Map<String, Long> objects = new LinkedHashMap<>();
            Set<String> ofJar = new java.util.HashSet<>();
            for (Map.Entry<String, JsonObject> e : manifest.files.entrySet()) {
                JsonObject entry = e.getValue();
                if (isObject(entry)) {
                    objects.put(
                        entry.get("obj")
                            .getAsString(),
                        Manifest.size(entry));
                    continue;
                }
                String recipe = hash(entry);
                recipes.put(e.getKey(), recipe);
                if (recipe.equals(built.get(e.getKey())) && new File(pack, e.getKey()).isFile()) {
                    continue;
                }
                pending.add(e.getKey());
                if (entry.has("raw")) {
                    ofJar.add(e.getKey());
                } else if (entry.has("png")) {
                    Set<String> read = new LinkedHashSet<>();
                    if (Images.reads(entry.get("png"), read)) {
                        ofJar.add(e.getKey());
                    }
                    for (String sha1 : read) {
                        if (!objects.containsKey(sha1)) {
                            objects.put(sha1, 0L);
                        }
                    }
                }
            }
            String fontRecipe = manifest.unifont == null ? null : hash(manifest.unifont);
            boolean font = fontRecipe != null && !fontBuilt(built, fontRecipe);
            if (font) {
                for (String key : new String[] { "hex", "hex_jp" }) {
                    JsonObject zip = manifest.unifont.getAsJsonObject(key);
                    objects.put(
                        zip.get("obj")
                            .getAsString(),
                        Manifest.size(zip));
                }
            }

            host.step("Downloading");
            Map<String, File> found = fetch(objects, !ofJar.isEmpty() && manifest.jar != null);
            File jar = found.get("jar");

            host.step("Building");
            Map<String, String> done = buildAll(pending, ofJar, jar, found, built, recipes, font, fontRecipe);

            // what an older remote.json had and this one has not
            for (String path : built.keySet()) {
                if (!done.containsKey(path) && !path.startsWith("#")) {
                    new File(pack, path).delete();
                }
            }
            writeBuilt(done);
            return result(found, done, !ofJar.isEmpty() && jar == null);
        } finally {
            host.end();
        }
    }

    private static boolean isObject(JsonObject entry) {
        return entry.has("obj") && entry.get("obj")
            .isJsonPrimitive();
    }

    private static String hash(JsonElement recipe) {
        return Store.sha1((BUILDER + recipe).getBytes(StandardCharsets.UTF_8));
    }

    private boolean fontBuilt(Map<String, String> built, String recipe) {
        if (!recipe.equals(built.get(UNIFONT))) {
            return false;
        }
        for (Map.Entry<String, String> e : built.entrySet()) {
            if (e.getValue()
                .equals(UNIFONT + recipe) && !new File(pack, e.getKey()).isFile()) {
                return false;
            }
        }
        return true;
    }

    /** The objects (and the jar, under "jar") found at hand or downloaded. */
    private Map<String, File> fetch(Map<String, Long> objects, boolean needJar) {
        Map<String, File> found = new ConcurrentHashMap<>();
        List<String> wanted = new ArrayList<>();
        for (Map.Entry<String, Long> e : objects.entrySet()) {
            File f = store.object(e.getKey(), e.getValue());
            if (f != null) {
                found.put(e.getKey(), f);
            } else {
                wanted.add(e.getKey());
            }
        }
        if (needJar) {
            File jar = store.jar(manifest.jar);
            if (jar != null) {
                found.put("jar", jar);
            }
        }
        boolean jarWanted = needJar && !found.containsKey("jar");
        if (!store.downloads() || wanted.isEmpty() && !jarWanted) {
            return found;
        }
        host.info("Downloading " + wanted.size() + " files" + (jarWanted ? " and the client jar" : ""));
        host.begin("Downloading", wanted.size() + (jarWanted ? 1 : 0));
        ExecutorService pool = Executors.newFixedThreadPool(DOWNLOADS, daemon("futureold-download"));
        try {
            List<Future<?>> all = new ArrayList<>();
            if (jarWanted) {
                all.add(pool.submit(() -> {
                    File jar = store.downloadJar(manifest.jar);
                    if (jar != null) {
                        found.put("jar", jar);
                    }
                    host.step("client " + manifest.jar.version + ".jar");
                }));
            }
            for (String sha1 : wanted) {
                all.add(pool.submit(() -> {
                    File f = store.downloadObject(sha1, objects.get(sha1));
                    if (f != null) {
                        found.put(sha1, f);
                    }
                    host.step(sha1);
                }));
            }
            waitAll(all);
        } finally {
            pool.shutdownNow();
            host.end();
        }
        return found;
    }

    /** Builds the pending files (without the jar, those that need nothing of it) and the unifont step; the recipes of the files now in the pack by their paths. */
    private Map<String, String> buildAll(List<String> pending, Set<String> ofJar, File jarFile,
        Map<String, File> found, Map<String, String> built, Map<String, String> recipes, boolean font, String fontRecipe) {
        Map<String, String> done = new ConcurrentHashMap<>();
        Set<String> waiting = new java.util.HashSet<>(pending);
        for (Map.Entry<String, String> e : recipes.entrySet()) {
            if (!waiting.contains(e.getKey())) {
                done.put(e.getKey(), e.getValue());
            }
        }
        // a file not built again keeps its old recipe, so it is tried on the next start
        for (String path : pending) {
            String old = built.get(path);
            if (old != null && new File(pack, path).isFile()) {
                done.put(path, old);
            }
        }
        // the pages stay until made again; the step's own mark only if it needs nothing
        if (fontRecipe != null) {
            for (Map.Entry<String, String> e : built.entrySet()) {
                if (e.getValue()
                    .startsWith(UNIFONT) && new File(pack, e.getKey()).isFile()) {
                    done.put(e.getKey(), e.getValue());
                }
            }
            if (!font) {
                done.put(UNIFONT, fontRecipe);
            }
        }
        if (pending.isEmpty() && !font) {
            return done;
        }
        ZipFile jar = null;
        try {
            if (jarFile != null) {
                try {
                    jar = new ZipFile(jarFile);
                } catch (IOException e) {
                    host.warn("Could not open " + jarFile, e);
                }
            }
            List<String> ready = new ArrayList<>(pending);
            if (jar == null && ready.removeAll(ofJar)) {
                host.info(ofJar.size() + " files wait for the client jar");
            }
            Images images = new Images(sources(jar, found));
            host.begin("Building", ready.size() + (font ? 1 : 0));
            ExecutorService pool = Executors.newFixedThreadPool(
                Math.max(
                    1,
                    Runtime.getRuntime()
                        .availableProcessors() - 1),
                daemon("futureold-build"));
            try {
                List<Future<?>> all = new ArrayList<>();
                AtomicInteger failed = new AtomicInteger();
                ZipFile zip = jar;
                for (String path : ready) {
                    all.add(pool.submit(() -> {
                        try {
                            Store.write(new File(pack, path), build(manifest.files.get(path), zip, images));
                            done.put(path, recipes.get(path));
                        } catch (IOException | RuntimeException e) {
                            if (failed.incrementAndGet() <= 20) {
                                host.warn("Could not build " + path, e);
                            }
                        }
                        host.step(path);
                    }));
                }
                if (font) {
                    all.add(pool.submit(() -> {
                        try {
                            buildFont(found, done, fontRecipe);
                        } catch (IOException | RuntimeException e) {
                            host.warn("Could not build the unifont pages", e);
                        }
                        host.step("unifont");
                    }));
                }
                waitAll(all);
                if (failed.get() > 0) {
                    host.info(failed.get() + " files could not be built");
                }
            } finally {
                pool.shutdownNow();
                host.end();
            }
        } finally {
            if (jar != null) {
                try {
                    jar.close();
                } catch (IOException ignored) {}
            }
        }
        return done;
    }

    private byte[] build(JsonObject entry, ZipFile jar, Images images) throws IOException {
        if (entry.has("text")) {
            return entry.get("text")
                .getAsString()
                .getBytes(StandardCharsets.UTF_8);
        }
        if (entry.has("raw")) {
            return jarFile(
                jar,
                entry.get("raw")
                    .getAsString());
        }
        if (entry.has("png")) {
            return images.file(entry.get("png"));
        }
        throw new IOException("Unknown recipe " + entry);
    }

    private void buildFont(Map<String, File> found, Map<String, String> done, String recipe) throws IOException {
        File hex = found.get(
            manifest.unifont.getAsJsonObject("hex")
                .get("obj")
                .getAsString());
        File hexJp = found.get(
            manifest.unifont.getAsJsonObject("hex_jp")
                .get("obj")
                .getAsString());
        if (hex == null || hexJp == null) {
            throw new FileNotFoundException("unifont.zip or unifont_jp.zip");
        }
        Map<String, byte[]> files = Unifont.build(manifest.unifont, hex, hexJp, host);
        for (Map.Entry<String, byte[]> e : files.entrySet()) {
            Store.write(new File(pack, e.getKey()), e.getValue());
        }
        // pages an older step made and this one did not
        for (Map.Entry<String, String> e : new ArrayList<>(done.entrySet())) {
            if (e.getValue()
                .startsWith(UNIFONT) && !files.containsKey(e.getKey())) {
                done.remove(e.getKey());
            }
        }
        for (String path : files.keySet()) {
            done.put(path, UNIFONT + recipe);
        }
        done.put(UNIFONT, recipe);
    }

    private Images.Sources sources(ZipFile jar, Map<String, File> found) {
        return new Images.Sources() {

            @Override
            public byte[] jar(String path) throws IOException {
                return jarFile(jar, path);
            }

            @Override
            public byte[] obj(String sha1) throws IOException {
                File f = found.get(sha1);
                if (f == null) {
                    throw new FileNotFoundException("object " + sha1);
                }
                byte[] bytes = Store.readAll(f);
                if (!sha1.equalsIgnoreCase(Store.sha1(bytes))) {
                    throw new IOException("Object " + sha1 + " is damaged: " + f);
                }
                return bytes;
            }

            @Override
            public byte[] old(String path) throws IOException {
                byte[] bytes = host.read(path);
                if (bytes == null) {
                    throw new FileNotFoundException("1.7.10's " + path);
                }
                return bytes;
            }
        };
    }

    private static byte[] jarFile(ZipFile jar, String path) throws IOException {
        if (jar == null) {
            throw new FileNotFoundException("No client jar for " + path);
        }
        ZipEntry e = jar.getEntry(path);
        if (e == null) {
            throw new FileNotFoundException(path + " in the client jar");
        }
        try (InputStream in = jar.getInputStream(e)) {
            return Store.readAll(in);
        }
    }

    private Result result(Map<String, File> found, Map<String, String> done, boolean noJar) {
        Map<String, File> files = new HashMap<>();
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, JsonObject> e : manifest.files.entrySet()) {
            String path = e.getKey();
            File f;
            if (isObject(e.getValue())) {
                f = found.get(
                    e.getValue()
                        .get("obj")
                        .getAsString());
            } else {
                f = new File(pack, path);
                f = f.isFile() ? f : null;
            }
            if (f != null) {
                files.put(path, f);
            } else {
                missing.add(path);
            }
        }
        for (String path : done.keySet()) {
            File f = new File(pack, path);
            if (!path.startsWith("#") && !files.containsKey(path) && f.isFile()) {
                files.put(path, f);
            }
        }
        // the animation of a picture that is not there would go to 1.7.10's picture of the same name
        files.keySet()
            .removeIf(path -> path.endsWith(META) && isMissing(path.substring(0, path.length() - META.length()), files));
        if (manifest.unifont != null && !done.containsKey(Unifont.SIZES)) {
            missing.add(Unifont.SIZES);
        }
        Collections.sort(missing);
        return new Result(Collections.unmodifiableMap(files), missing, noJar);
    }

    private boolean isMissing(String path, Map<String, File> files) {
        return manifest.files.containsKey(path) && !files.containsKey(path);
    }

    private Map<String, String> readBuilt() {
        Map<String, String> built = new HashMap<>();
        File file = new File(pack, "built.json");
        if (!file.isFile()) {
            return built;
        }
        try (Reader in = new InputStreamReader(new java.io.FileInputStream(file), StandardCharsets.UTF_8)) {
            for (Map.Entry<String, JsonElement> e : new JsonParser().parse(in)
                .getAsJsonObject()
                .entrySet()) {
                built.put(
                    e.getKey(),
                    e.getValue()
                        .getAsString());
            }
        } catch (IOException | RuntimeException e) {
            host.warn("Could not read " + file + ": all is built again", e);
        }
        return built;
    }

    private void writeBuilt(Map<String, String> done) {
        JsonObject o = new JsonObject();
        for (Map.Entry<String, String> e : new java.util.TreeMap<>(done).entrySet()) {
            o.add(e.getKey(), new JsonPrimitive(e.getValue()));
        }
        try {
            Store.write(new File(pack, "built.json"), o.toString()
                .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            host.warn("Could not write built.json", e);
        }
    }

    private static void waitAll(List<Future<?>> all) {
        for (Future<?> f : all) {
            try {
                f.get();
            } catch (InterruptedException e) {
                Thread.currentThread()
                    .interrupt();
                return;
            } catch (java.util.concurrent.ExecutionException e) {
                // each task tells its own failure
            }
        }
    }

    private static java.util.concurrent.ThreadFactory daemon(String name) {
        AtomicInteger n = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, name + "-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}
