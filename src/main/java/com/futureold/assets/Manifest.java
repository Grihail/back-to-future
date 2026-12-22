package com.futureold.assets;

import java.io.IOException;
import java.io.Reader;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** assets/futureold/remote.json: the client jar, the unifont step and the recipe of each file (docs/remote-assets.md). */
public final class Manifest {

    /** 26.4's client jar. */
    public static final class Jar {

        public final String version, url, sha1;
        public final long size;

        Jar(JsonObject o) {
            version = o.get("version")
                .getAsString();
            url = o.get("url")
                .getAsString();
            sha1 = o.get("sha1")
                .getAsString();
            size = o.has("size") ? o.get("size")
                .getAsLong() : 0L;
        }
    }

    public final int format;
    public final Jar jar;
    /** The unifont step, or null. */
    public final JsonObject unifont;
    /** Recipes by their paths in the pack, in the file's order. */
    public final Map<String, JsonObject> files;

    private Manifest(JsonObject root) throws IOException {
        format = root.has("format") ? root.get("format")
            .getAsInt() : 0;
        if (format != 1) {
            throw new IOException("remote.json of format " + format);
        }
        jar = root.has("jar") ? new Jar(root.getAsJsonObject("jar")) : null;
        unifont = root.has("unifont") ? root.getAsJsonObject("unifont") : null;
        Map<String, JsonObject> f = new LinkedHashMap<>();
        if (root.has("files")) {
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("files")
                .entrySet()) {
                f.put(e.getKey(), e.getValue()
                    .getAsJsonObject());
            }
        }
        files = Collections.unmodifiableMap(f);
    }

    public static Manifest read(Reader in) throws IOException {
        try {
            return new Manifest(
                new JsonParser().parse(in)
                    .getAsJsonObject());
        } catch (RuntimeException e) {
            throw new IOException("Broken remote.json", e);
        }
    }

    /** The size an object entry or the unifont's zip gives, 0 if none. */
    public static long size(JsonObject entry) {
        return entry.has("size") ? entry.get("size")
            .getAsLong() : 0L;
    }
}
