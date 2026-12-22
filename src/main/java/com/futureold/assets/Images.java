package com.futureold.assets;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** The picture expressions of remote.json, pixel for pixel as the generator's PIL makes them. */
public final class Images {

    /** Where the pictures of an expression's leaves come from. */
    public interface Sources {

        /** A file of 26.4's client jar. */
        byte[] jar(String path) throws IOException;

        /** An asset object of Mojang by its SHA-1. */
        byte[] obj(String sha1) throws IOException;

        /** A file of 1.7.10's jar. */
        byte[] old(String path) throws IOException;
    }

    private static final int CACHED = 256;

    private final Sources sources;
    /** Decoded leaves: one atlas is cut into many pictures. */
    private final Map<String, Pixels> cache = new LinkedHashMap<String, Pixels>(CACHED, 0.75F, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Pixels> eldest) {
            return size() > CACHED;
        }
    };

    public Images(Sources sources) {
        this.sources = sources;
    }

    /** A png entry's file: RGB without alpha if the expression is rgb, else RGBA. */
    public byte[] file(JsonElement expression) throws IOException {
        return Png.encode(eval(expression), !expression.getAsJsonObject()
            .has("rgb"));
    }

    public Pixels eval(JsonElement expression) throws IOException {
        JsonObject e = expression.getAsJsonObject();
        if (e.has("jar") || e.has("obj") || e.has("old")) {
            return leaf(e);
        }
        if (e.has("crop")) {
            int[] box = ints(e.getAsJsonArray("crop"));
            return crop(eval(e.get("of")), box[0], box[1], box[2], box[3]);
        }
        if (e.has("flip")) {
            return flip(
                eval(e.get("of")),
                "x".equals(
                    e.get("flip")
                        .getAsString()));
        }
        if (e.has("rot")) {
            return rotate(
                eval(e.get("of")),
                e.get("rot")
                    .getAsInt());
        }
        if (e.has("resize")) {
            int[] size = ints(e.getAsJsonArray("resize"));
            return resize(eval(e.get("of")), size[0], size[1]);
        }
        if (e.has("canvas") || e.has("base")) {
            Pixels canvas;
            if (e.has("base")) {
                Pixels base = eval(e.get("base"));
                canvas = new Pixels(base.width, base.height, base.argb.clone());
            } else {
                int[] size = ints(e.getAsJsonArray("canvas"));
                canvas = new Pixels(size[0], size[1]);
            }
            if (e.has("paste")) {
                for (JsonElement p : e.getAsJsonArray("paste")) {
                    JsonObject paste = p.getAsJsonObject();
                    int[] at = ints(paste.getAsJsonArray("at"));
                    paste(canvas, eval(paste.get("of")), at[0], at[1]);
                }
            }
            return canvas;
        }
        if (e.has("over")) {
            Pixels out = null;
            for (JsonElement layer : e.getAsJsonArray("over")) {
                Pixels p = eval(layer);
                out = out == null ? p : over(out, p);
            }
            if (out == null) {
                throw new IOException("Nothing to lay over");
            }
            return out;
        }
        if (e.has("rgb")) {
            Pixels p = eval(e.get("rgb"));
            int[] out = new int[p.argb.length];
            for (int i = 0; i < out.length; i++) {
                out[i] = p.argb[i] | 0xFF000000;
            }
            return new Pixels(p.width, p.height, out);
        }
        if (e.has("recolor")) {
            return recolor(eval(e.get("recolor")), e.getAsJsonArray("map"));
        }
        if (e.has("milk")) {
            Pixels p = eval(e.get("milk"));
            int[] out = new int[p.argb.length];
            for (int i = 0; i < out.length; i++) {
                int c = p.argb[i];
                out[i] = Png.argb(255, milk(c >> 16 & 255), milk(c >> 8 & 255), milk(c & 255));
            }
            return new Pixels(p.width, p.height, out);
        }
        throw new IOException("Unknown picture expression " + e);
    }

    /** The objects and whether the client jar a picture expression reads. */
    public static boolean reads(JsonElement e, Set<String> objects) {
        boolean jar = false;
        if (e.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : e.getAsJsonObject()
                .entrySet()) {
                JsonElement v = entry.getValue();
                if (v.isJsonPrimitive()) {
                    if ("obj".equals(entry.getKey())) {
                        objects.add(v.getAsString());
                    } else if ("jar".equals(entry.getKey())) {
                        jar = true;
                    }
                } else {
                    jar |= reads(v, objects);
                }
            }
        } else if (e.isJsonArray()) {
            for (JsonElement v : e.getAsJsonArray()) {
                jar |= reads(v, objects);
            }
        }
        return jar;
    }

    private Pixels leaf(JsonObject e) throws IOException {
        String key = e.toString();
        synchronized (cache) {
            Pixels p = cache.get(key);
            if (p != null) {
                return p;
            }
        }
        byte[] bytes = e.has("jar") ? sources.jar(
            e.get("jar")
                .getAsString())
            : e.has("obj") ? sources.obj(
                e.get("obj")
                    .getAsString())
                : sources.old(
                    e.get("old")
                        .getAsString());
        Pixels p = Png.decode(bytes);
        synchronized (cache) {
            cache.put(key, p);
        }
        return p;
    }

    private static int[] ints(JsonArray a) {
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i)
                .getAsInt();
        }
        return out;
    }

    /** PIL's crop: what lies outside the picture is clear black. */
    static Pixels crop(Pixels p, int x0, int y0, int x1, int y1) {
        int w = Math.max(0, x1 - x0), h = Math.max(0, y1 - y0);
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int sy = y0 + y;
            if (sy < 0 || sy >= p.height) {
                continue;
            }
            for (int x = 0; x < w; x++) {
                int sx = x0 + x;
                if (sx >= 0 && sx < p.width) {
                    out[y * w + x] = p.argb[sy * p.width + sx];
                }
            }
        }
        return new Pixels(w, h, out);
    }

    static Pixels flip(Pixels p, boolean leftRight) {
        int[] out = new int[p.argb.length];
        for (int y = 0; y < p.height; y++) {
            for (int x = 0; x < p.width; x++) {
                out[y * p.width + x] = leftRight ? p.argb[y * p.width + p.width - 1 - x]
                    : p.argb[(p.height - 1 - y) * p.width + x];
            }
        }
        return new Pixels(p.width, p.height, out);
    }

    /** PIL's rotate by a right angle counterclockwise, which is its transpose for these. */
    static Pixels rotate(Pixels p, int degrees) throws IOException {
        int turn = ((degrees % 360) + 360) % 360;
        if (turn == 0) {
            return p;
        }
        if (turn != 90 && turn != 180 && turn != 270) {
            throw new IOException("Rotation by " + degrees);
        }
        if (turn != 180 && p.width != p.height) {
            // PIL turns a picture that is not square inside its own frame, which the generator never asks for
            throw new IOException("Rotation of a picture not square");
        }
        int w = p.width, h = p.height;
        int ow = turn == 180 ? w : h, oh = turn == 180 ? h : w;
        int[] out = new int[ow * oh];
        for (int y = 0; y < oh; y++) {
            for (int x = 0; x < ow; x++) {
                int sx, sy;
                if (turn == 90) {
                    sx = w - 1 - y;
                    sy = x;
                } else if (turn == 180) {
                    sx = w - 1 - x;
                    sy = h - 1 - y;
                } else {
                    sx = y;
                    sy = h - 1 - x;
                }
                out[y * ow + x] = p.argb[sy * w + sx];
            }
        }
        return new Pixels(ow, oh, out);
    }

    /** Pillow's NEAREST: the sample at the middle of each pixel, stepped in doubles as its ImagingScaleAffine does. */
    static Pixels resize(Pixels p, int w, int h) {
        if (w == p.width && h == p.height) {
            return p;
        }
        int[] xs = nearest(p.width, w), ys = nearest(p.height, h);
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (xs[x] >= 0 && ys[y] >= 0) {
                    out[y * w + x] = p.argb[ys[y] * p.width + xs[x]];
                }
            }
        }
        return new Pixels(w, h, out);
    }

    private static int[] nearest(int from, int to) {
        double step = (double) from / to, at = step * 0.5;
        int[] out = new int[to];
        for (int i = 0; i < to; i++) {
            int v = at < 0.0 ? -1 : (int) at;
            out[i] = v < from ? v : -1;
            at += step;
        }
        return out;
    }

    /** PIL's paste without a mask: the pixels replaced, cut at the canvas's edges. */
    static void paste(Pixels canvas, Pixels p, int x0, int y0) {
        for (int y = 0; y < p.height; y++) {
            int ty = y0 + y;
            if (ty < 0 || ty >= canvas.height) {
                continue;
            }
            for (int x = 0; x < p.width; x++) {
                int tx = x0 + x;
                if (tx >= 0 && tx < canvas.width) {
                    canvas.argb[ty * canvas.width + tx] = p.argb[y * p.width + x];
                }
            }
        }
    }

    /** Image.alpha_composite(dst, src): the integer maths of Pillow's AlphaComposite.c. */
    static Pixels over(Pixels dst, Pixels src) throws IOException {
        if (dst.width != src.width || dst.height != src.height) {
            throw new IOException(
                "Layers of other sizes: " + dst.width + "x" + dst.height + ", " + src.width + "x" + src.height);
        }
        int[] out = new int[dst.argb.length];
        for (int i = 0; i < out.length; i++) {
            int d = dst.argb[i], s = src.argb[i];
            long sa = s >>> 24;
            if (sa == 0) {
                out[i] = d;
                continue;
            }
            long da = d >>> 24;
            long blend = da * (255 - sa);
            long outa255 = sa * 255 + blend;
            long coef1 = sa * 255 * 255 * 128 / outa255;
            long coef2 = 255 * 128 - coef1;
            int r = channel((s >> 16 & 255) * coef1 + (d >> 16 & 255) * coef2);
            int g = channel((s >> 8 & 255) * coef1 + (d >> 8 & 255) * coef2);
            int b = channel((s & 255) * coef1 + (d & 255) * coef2);
            out[i] = Png.argb((int) div255(outa255 + 0x80), r, g, b);
        }
        return new Pixels(dst.width, dst.height, out);
    }

    private static int channel(long v) {
        return (int) (div255(v + (0x80L << 7)) >> 7);
    }

    private static long div255(long a) {
        return ((a >> 8) + a) >> 8;
    }

    /** The generator's paletted: a seen pixel of a colour in the table takes the new colour and its alpha times the table's. */
    static Pixels recolor(Pixels p, JsonArray map) {
        Map<Integer, int[]> to = new java.util.HashMap<>();
        for (JsonElement row : map) {
            int[] v = ints(row.getAsJsonArray());
            to.put(v[0] << 16 | v[1] << 8 | v[2], new int[] { v[3], v[4], v[5], v[6] });
        }
        int[] out = new int[p.argb.length];
        for (int i = 0; i < out.length; i++) {
            int c = p.argb[i], a = c >>> 24;
            int[] n = a > 0 ? to.get(c & 0xFFFFFF) : null;
            out[i] = n == null ? c : Png.argb(a * n[3] / 255, n[0], n[1], n[2]);
        }
        return new Pixels(p.width, p.height, out);
    }

    private static int milk(int c) {
        return 255 - (255 - c) * 35 / 100;
    }
}
