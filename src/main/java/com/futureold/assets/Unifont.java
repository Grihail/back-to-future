package com.futureold.assets;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** 26.4's Unifont in 1.7.10's pages and glyph_sizes.bin: tools/blocks/fonts.py in Java. */
public final class Unifont {

    private static final int SIZE = 16;
    public static final String SIZES = "assets/minecraft/font/glyph_sizes.bin";

    /** 1.7.10's files the pages start from. */
    public interface Old {

        /** A file of 1.7.10's jar, or null if it has none. */
        byte[] read(String path) throws IOException;
    }

    /** Glyphs of a unihex zip by code (the first plane and what is moved into it): widths, 0 for none, and 16 rows each. */
    private static final class Glyphs {

        final int[] width = new int[65536];
        final long[][] rows = new long[65536][];
    }

    private Unifont() {}

    public static String page(int page) {
        return String.format(java.util.Locale.ROOT, "unicode_page_%02x.png", page);
    }

    /** The files of the unifont step by their paths in the pack. */
    public static Map<String, byte[]> build(JsonObject spec, File hex, File hexJp, Old old) throws IOException {
        // the languages' letters above U+FFFF, where their lang files have them
        Map<Integer, Integer> moved = new HashMap<>();
        if (spec.has("moved")) {
            for (JsonElement e : spec.getAsJsonArray("moved")) {
                JsonObject o = e.getAsJsonObject();
                moved.put(
                    o.get("from")
                        .getAsInt(),
                    o.get("to")
                        .getAsInt());
            }
        }
        Glyphs glyphs = read(hex, moved), japanese = read(hexJp, new HashMap<>());
        JsonArray overrides = spec.getAsJsonArray("overrides"), overridesJp = spec.getAsJsonArray("overrides_jp");
        byte[] sizes = old.read(SIZES);
        if (sizes == null || sizes.length != 65536) {
            throw new IOException("No 1.7.10 glyph_sizes.bin");
        }
        sizes = sizes.clone();
        Map<String, byte[]> out = new LinkedHashMap<>();
        for (int page = 0; page < 256; page++) {
            if (page >= 0xD8 && page <= 0xDF) {
                continue;
            }
            String name = page(page);
            byte[] img = pageImage(old.read("assets/minecraft/textures/font/" + name));
            int first = page << 8;
            for (int code = first; code < first + 256; code++) {
                int width = glyphs.width[code];
                if (width == 0 || width > SIZE) {
                    continue;
                }
                put(img, code, width, glyphs.rows[code]);
                int[] lr = bounds(code, width, glyphs.rows[code], overrides);
                // 0 is 1.7.10's "no such glyph"
                int size = lr[0] << 4 | lr[1];
                sizes[code] = (byte) (size == 0 ? 1 : size);
            }
            boolean any = false;
            for (int code = first; code < first + 256; code++) {
                any |= sizes[code] != 0;
            }
            if (any) {
                out.put("assets/minecraft/textures/font/" + name, Png.encodeMask(256, 256, img));
            }
            boolean changed = false;
            for (int code = first; code < first + 256; code++) {
                int width = japanese.width[code];
                if (width == 0 || width > SIZE) {
                    continue;
                }
                int[] lr = bounds(code, width, japanese.rows[code], overridesJp);
                // one table of sizes for both: a Japanese form of another width is left out
                if ((lr[0] << 4 | lr[1]) != (sizes[code] & 255)) {
                    continue;
                }
                put(img, code, width, japanese.rows[code]);
                changed = true;
            }
            if (changed) {
                out.put("assets/futureold/textures/font/jp/" + name, Png.encodeMask(256, 256, img));
            }
        }
        out.put(SIZES, sizes);
        return out;
    }

    private static Glyphs read(File zip, Map<Integer, Integer> moved) throws IOException {
        Glyphs g = new Glyphs();
        try (ZipFile z = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> entries = z.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (!e.getName()
                    .endsWith(".hex")) {
                    continue;
                }
                String text;
                try (InputStream in = z.getInputStream(e)) {
                    text = new String(Store.readAll(in), "US-ASCII");
                }
                for (String line : text.trim()
                    .split("\\s+")) {
                    int colon = line.indexOf(':');
                    if (colon < 0) {
                        continue;
                    }
                    int code = Integer.parseInt(line.substring(0, colon), 16);
                    code = moved.getOrDefault(code, code);
                    if (code >= 65536) {
                        continue;
                    }
                    String bits = line.substring(colon + 1);
                    int digits = bits.length() / SIZE;
                    if (digits == 0) {
                        continue;
                    }
                    long[] rows = new long[(bits.length() + digits - 1) / digits];
                    for (int i = 0, r = 0; i < bits.length(); i += digits, r++) {
                        rows[r] = Long.parseLong(bits.substring(i, Math.min(bits.length(), i + digits)), 16);
                    }
                    g.width[code] = digits * 4;
                    g.rows[code] = rows;
                }
            }
        }
        return g;
    }

    /** UnihexProvider's left and right columns: an override's, else the ink's; a blank glyph's, its whole width. */
    private static int[] bounds(int code, int width, long[] rows, JsonArray overrides) {
        if (overrides != null) {
            for (JsonElement e : overrides) {
                JsonObject o = e.getAsJsonObject();
                if (o.get("from")
                    .getAsInt() <= code
                    && code <= o.get("to")
                        .getAsInt()) {
                    return new int[] { o.get("left")
                        .getAsInt(),
                        o.get("right")
                            .getAsInt() };
                }
            }
        }
        long mask = 0;
        for (long r : rows) {
            mask |= r;
        }
        if (mask == 0) {
            return new int[] { 0, Math.min(width, SIZE - 1) };
        }
        int bitLength = 64 - Long.numberOfLeadingZeros(mask);
        return new int[] { width - bitLength, width - 1 - Long.numberOfTrailingZeros(mask) };
    }

    /** A page of 1.7.10 as 0 or 255 by its alpha, or an empty one. */
    private static byte[] pageImage(byte[] old) throws IOException {
        byte[] img = new byte[256 * 256];
        if (old != null) {
            Pixels p = Png.decode(old);
            for (int y = 0; y < Math.min(256, p.height); y++) {
                for (int x = 0; x < Math.min(256, p.width); x++) {
                    if (p.argb[y * p.width + x] >>> 24 != 0) {
                        img[y * 256 + x] = (byte) 255;
                    }
                }
            }
        }
        return img;
    }

    /** A glyph into its cell, the cell's old pixels cleared. */
    private static void put(byte[] img, int code, int width, long[] rows) {
        int x0 = code % 16 * SIZE, y0 = (code & 255) / 16 * SIZE;
        for (int y = 0; y < SIZE; y++) {
            long row = y < rows.length ? rows[y] : 0;
            for (int x = 0; x < SIZE; x++) {
                boolean on = x < width && (row >> (width - 1 - x) & 1) != 0;
                img[(y0 + y) * 256 + x0 + x] = on ? (byte) 255 : 0;
            }
        }
    }
}
