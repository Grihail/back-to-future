package com.futureold.worldgen.platform;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import com.futureold.worldgen.annotations.Nullable;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

/** Reads 26.3 data files bundled in the mod as JSON. */
public final class DataPack {

    private static final String ROOT = "/assets/futureold/worldgen/data/";

    private DataPack() {}

    private static final java.util.Map<String, java.util.List<String>> LISTED = new java.util.concurrent.ConcurrentHashMap<>();

    /** Sorted paths of the data files in a folder with the extension, without it. */
    public static java.util.List<String> list(String namespace, String folder, String extension) {
        return LISTED.computeIfAbsent(namespace + "/" + folder + "/" + extension, k -> scan(namespace + "/" + folder + "/", extension));
    }

    private static java.util.List<String> scan(String dir, String extension) {
        java.util.List<String> out = new java.util.ArrayList<>();
        // a file the mod always has: where its data is (a jar's entry, or a file)
        java.net.URL known = DataPack.class.getResource(ROOT + "futureold/structure_steps.json");
        try {
            if (known == null) {
                return out;
            }
            String prefix = ROOT.substring(1) + dir;
            if ("jar".equals(known.getProtocol())) {
                String path = known.getPath();
                java.io.File jar = new java.io.File(new java.net.URI(path.substring(0, path.indexOf("!/"))));
                try (java.util.jar.JarFile file = new java.util.jar.JarFile(jar)) {
                    java.util.Enumeration<java.util.jar.JarEntry> entries = file.entries();
                    while (entries.hasMoreElements()) {
                        String name = entries.nextElement().getName();
                        if (name.startsWith(prefix) && name.endsWith(extension)) {
                            out.add(name.substring(prefix.length(), name.length() - extension.length()));
                        }
                    }
                }
            } else {
                java.nio.file.Path root = java.nio.file.Paths.get(known.toURI()).getParent().getParent().resolve(dir);
                if (java.nio.file.Files.isDirectory(root)) {
                    try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files.walk(root)) {
                        files.filter(f -> f.getFileName().toString().endsWith(extension)).forEach(f -> {
                            String rel = root.relativize(f).toString().replace(java.io.File.separatorChar, '/');
                            out.add(rel.substring(0, rel.length() - extension.length()));
                        });
                    }
                }
            }
        } catch (java.io.IOException | java.net.URISyntaxException | RuntimeException e) {
            org.apache.logging.log4j.LogManager.getLogger("futureold-worldgen").warn("Cannot list data/{}", dir, e);
        }
        java.util.Collections.sort(out);
        return java.util.Collections.unmodifiableList(out);
    }

    /** Whether the mod has data/{namespace}/{path}. */
    public static boolean exists(String namespace, String path) {
        return DataPack.class.getResource(ROOT + namespace + "/" + path) != null;
    }

    /** data/{namespace}/{path} or null when the mod has no such file. */
    public static @Nullable JsonElement read(String namespace, String path) {
        try (InputStream in = DataPack.class.getResourceAsStream(ROOT + namespace + "/" + path)) {
            if (in == null) {
                return null;
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return new JsonParser().parse(reader);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read data/" + namespace + "/" + path, e);
        }
    }
}
