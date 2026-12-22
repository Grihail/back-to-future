package com.futureold.assets;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** PNG to ARGB as PIL's convert('RGBA') reads it, and ARGB to PNG; ImageIO lightens grey PNGs and blackens their clear pixels. */
public final class Png {

    private static final byte[] SIGNATURE = { (byte) 137, 'P', 'N', 'G', 13, 10, 26, 10 };
    /** Adam7's passes: first column, first row, column step, row step. */
    private static final int[][] ADAM7 = { { 0, 0, 8, 8 }, { 4, 0, 8, 8 }, { 0, 4, 4, 8 }, { 2, 0, 4, 4 },
        { 0, 2, 2, 4 }, { 1, 0, 2, 2 }, { 0, 1, 1, 2 } };

    private Png() {}

    public static Pixels decode(byte[] data) throws IOException {
        for (int i = 0; i < SIGNATURE.length; i++) {
            if (data.length < 8 || data[i] != SIGNATURE[i]) {
                throw new IOException("Not a PNG");
            }
        }
        int width = 0, height = 0, depth = 0, type = -1, interlace = 0;
        byte[] palette = new byte[0];
        byte[] trns = null;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        int at = 8;
        while (at + 8 <= data.length) {
            int length = int32(data, at);
            String name = new String(data, at + 4, 4, "ISO-8859-1");
            int body = at + 8;
            if (length < 0 || body + length > data.length) {
                throw new IOException("Broken PNG chunk " + name);
            }
            if ("IHDR".equals(name)) {
                width = int32(data, body);
                height = int32(data, body + 4);
                depth = data[body + 8] & 255;
                type = data[body + 9] & 255;
                interlace = data[body + 12] & 255;
            } else if ("PLTE".equals(name)) {
                palette = java.util.Arrays.copyOfRange(data, body, body + length);
            } else if ("tRNS".equals(name)) {
                trns = java.util.Arrays.copyOfRange(data, body, body + length);
            } else if ("IDAT".equals(name)) {
                idat.write(data, body, length);
            } else if ("IEND".equals(name)) {
                break;
            }
            at = body + length + 4;
        }
        int channels = type == 0 ? 1 : type == 2 ? 3 : type == 3 ? 1 : type == 4 ? 2 : type == 6 ? 4 : -1;
        if (channels < 0 || width <= 0 || height <= 0 || depth == 0) {
            throw new IOException("Unsupported PNG: type " + type + ", depth " + depth);
        }
        int bits = channels * depth;
        long size = 0;
        if (interlace == 0) {
            size = (long) height * (1 + rowBytes(width, bits));
        } else {
            for (int[] p : ADAM7) {
                int pw = (width - p[0] + p[2] - 1) / p[2], ph = (height - p[1] + p[3] - 1) / p[3];
                if (pw > 0 && ph > 0) {
                    size += (long) ph * (1 + rowBytes(pw, bits));
                }
            }
        }
        byte[] raw = inflate(idat.toByteArray(), (int) size);
        Decoder d = new Decoder(type, depth, channels, palette, trns);
        int[] out = new int[width * height];
        if (interlace == 0) {
            unfilter(raw, 0, width, height, bits);
            d.rows(raw, 0, width, height, bits, out, width, 0, 0, 1, 1);
        } else {
            int offset = 0;
            for (int[] p : ADAM7) {
                int pw = (width - p[0] + p[2] - 1) / p[2], ph = (height - p[1] + p[3] - 1) / p[3];
                if (pw <= 0 || ph <= 0) {
                    continue;
                }
                unfilter(raw, offset, pw, ph, bits);
                d.rows(raw, offset, pw, ph, bits, out, width, p[0], p[1], p[2], p[3]);
                offset += ph * (1 + rowBytes(pw, bits));
            }
        }
        return new Pixels(width, height, out);
    }

    private static int rowBytes(int width, int bits) {
        return (int) (((long) width * bits + 7) / 8);
    }

    private static byte[] inflate(byte[] z, int size) throws IOException {
        Inflater inflater = new Inflater();
        inflater.setInput(z);
        byte[] out = new byte[size];
        int n = 0;
        try {
            while (n < size) {
                int got = inflater.inflate(out, n, size - n);
                if (got == 0 && (inflater.finished() || inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                n += got;
            }
        } catch (DataFormatException e) {
            throw new IOException("Broken PNG data", e);
        } finally {
            inflater.end();
        }
        if (n < size) {
            throw new IOException("PNG data too short: " + n + " of " + size);
        }
        return out;
    }

    /** Undoes the rows' filters in place; each row keeps its filter byte in front. */
    private static void unfilter(byte[] b, int offset, int width, int height, int bits) throws IOException {
        int stride = rowBytes(width, bits), bpp = Math.max(1, bits / 8);
        for (int y = 0; y < height; y++) {
            int row = offset + y * (stride + 1), filter = b[row] & 255, prev = row - stride - 1;
            for (int i = 1; i <= stride; i++) {
                int a = i > bpp ? b[row + i - bpp] & 255 : 0;
                int up = y > 0 ? b[prev + i] & 255 : 0;
                int c = y > 0 && i > bpp ? b[prev + i - bpp] & 255 : 0;
                int v = b[row + i] & 255;
                switch (filter) {
                    case 0:
                        break;
                    case 1:
                        v += a;
                        break;
                    case 2:
                        v += up;
                        break;
                    case 3:
                        v += (a + up) >> 1;
                        break;
                    case 4:
                        v += paeth(a, up, c);
                        break;
                    default:
                        throw new IOException("Unknown PNG filter " + filter);
                }
                b[row + i] = (byte) v;
            }
        }
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        return pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
    }

    /** Samples to ARGB by PIL's rules: tRNS keys are compared with the 8-bit value, 16-bit grey is clipped, other 16-bit takes the high byte. */
    private static final class Decoder {

        final int type, depth, channels;
        final byte[] palette, trns;
        final int keyGray, keyR, keyG, keyB;

        Decoder(int type, int depth, int channels, byte[] palette, byte[] trns) {
            this.type = type;
            this.depth = depth;
            this.channels = channels;
            this.palette = palette;
            this.trns = trns;
            boolean gray = type == 0 && trns != null && trns.length >= 2;
            boolean rgb = type == 2 && trns != null && trns.length >= 6;
            keyGray = gray ? int16(trns, 0) : -1;
            keyR = rgb ? int16(trns, 0) : -1;
            keyG = rgb ? int16(trns, 2) : -1;
            keyB = rgb ? int16(trns, 4) : -1;
        }

        void rows(byte[] b, int offset, int w, int h, int bits, int[] out, int outWidth, int x0, int y0, int dx,
            int dy) {
            int stride = rowBytes(w, bits);
            for (int y = 0; y < h; y++) {
                int row = offset + y * (stride + 1) + 1, to = (y0 + y * dy) * outWidth + x0;
                for (int x = 0; x < w; x++) {
                    out[to + x * dx] = pixel(b, row, x);
                }
            }
        }

        private int sample(byte[] b, int row, int x, int c) {
            if (depth < 8) {
                int bit = x * depth;
                return (b[row + (bit >> 3)] & 255) >> (8 - depth - (bit & 7)) & (1 << depth) - 1;
            }
            int i = x * channels + c;
            return depth == 8 ? b[row + i] & 255 : (b[row + 2 * i] & 255) << 8 | b[row + 2 * i + 1] & 255;
        }

        /** A sample as 8 bits: PIL unpacks 16-bit colour by its high byte. */
        private int high(int v) {
            return depth == 16 ? v >> 8 : v;
        }

        private int pixel(byte[] b, int row, int x) {
            switch (type) {
                case 0: {
                    int v = sample(b, row, x, 0);
                    int g = depth == 1 ? v * 255 : depth == 2 ? v * 85 : depth == 4 ? v * 17 : depth == 8 ? v
                        : Math.min(v, 255);
                    return argb(g == keyGray ? 0 : 255, g, g, g);
                }
                case 2: {
                    int r = high(sample(b, row, x, 0)), g = high(sample(b, row, x, 1)), bl = high(sample(b, row, x, 2));
                    return argb(r == keyR && g == keyG && bl == keyB ? 0 : 255, r, g, bl);
                }
                case 3: {
                    int i = sample(b, row, x, 0);
                    int a = trns != null && i < trns.length ? trns[i] & 255 : 255;
                    if (i * 3 + 2 >= palette.length) {
                        return argb(a, 0, 0, 0);
                    }
                    return argb(a, palette[i * 3] & 255, palette[i * 3 + 1] & 255, palette[i * 3 + 2] & 255);
                }
                case 4: {
                    int g = high(sample(b, row, x, 0));
                    return argb(high(sample(b, row, x, 1)), g, g, g);
                }
                default:
                    return argb(
                        high(sample(b, row, x, 3)),
                        high(sample(b, row, x, 0)),
                        high(sample(b, row, x, 1)),
                        high(sample(b, row, x, 2)));
            }
        }
    }

    static int argb(int a, int r, int g, int b) {
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** 8-bit RGBA, or RGB (alpha dropped) when alpha is false. */
    public static byte[] encode(Pixels p, boolean alpha) throws IOException {
        int bpp = alpha ? 4 : 3, stride = p.width * bpp;
        byte[] raw = new byte[p.height * (stride + 1)];
        byte[] line = new byte[stride], prev = new byte[stride], best = new byte[stride], tried = new byte[stride];
        for (int y = 0; y < p.height; y++) {
            for (int x = 0; x < p.width; x++) {
                int c = p.argb[y * p.width + x], o = x * bpp;
                line[o] = (byte) (c >> 16);
                line[o + 1] = (byte) (c >> 8);
                line[o + 2] = (byte) c;
                if (alpha) {
                    line[o + 3] = (byte) (c >>> 24);
                }
            }
            // the filter with the least sum of bytes as signed, the usual guess of what packs best
            int bestFilter = 0;
            long bestSum = Long.MAX_VALUE;
            for (int f = 0; f <= 4; f++) {
                long sum = 0;
                for (int i = 0; i < stride; i++) {
                    int a = i >= bpp ? line[i - bpp] & 255 : 0, up = y > 0 ? prev[i] & 255 : 0;
                    int c = y > 0 && i >= bpp ? prev[i - bpp] & 255 : 0, v = line[i] & 255;
                    int out = f == 0 ? v : f == 1 ? v - a : f == 2 ? v - up : f == 3 ? v - ((a + up) >> 1)
                        : v - paeth(a, up, c);
                    tried[i] = (byte) out;
                    sum += Math.abs((int) (byte) out);
                }
                if (sum < bestSum) {
                    bestSum = sum;
                    bestFilter = f;
                    System.arraycopy(tried, 0, best, 0, stride);
                }
            }
            raw[y * (stride + 1)] = (byte) bestFilter;
            System.arraycopy(best, 0, raw, y * (stride + 1) + 1, stride);
            byte[] t = prev;
            prev = line;
            line = t;
        }
        return file(p.width, p.height, 8, alpha ? 6 : 2, raw, null, null);
    }

    /** White on nothing in 1 bit with a palette of two: a pixel is set where its byte is not 0. */
    public static byte[] encodeMask(int width, int height, byte[] mask) throws IOException {
        int stride = (width + 7) / 8;
        byte[] raw = new byte[height * (stride + 1)];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (mask[y * width + x] != 0) {
                    raw[y * (stride + 1) + 1 + (x >> 3)] |= (byte) (0x80 >> (x & 7));
                }
            }
        }
        byte[] palette = { (byte) 255, (byte) 255, (byte) 255, (byte) 255, (byte) 255, (byte) 255 };
        return file(width, height, 1, 3, raw, palette, new byte[] { 0, (byte) 255 });
    }

    private static byte[] file(int width, int height, int depth, int type, byte[] raw, byte[] palette, byte[] trns)
        throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(SIGNATURE);
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        DataOutputStream h = new DataOutputStream(header);
        h.writeInt(width);
        h.writeInt(height);
        h.write(new byte[] { (byte) depth, (byte) type, 0, 0, 0 });
        chunk(out, "IHDR", header.toByteArray());
        if (palette != null) {
            chunk(out, "PLTE", palette);
        }
        if (trns != null) {
            chunk(out, "tRNS", trns);
        }
        Deflater deflater = new Deflater(9);
        deflater.setInput(raw);
        deflater.finish();
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        while (!deflater.finished()) {
            z.write(buf, 0, deflater.deflate(buf));
        }
        deflater.end();
        chunk(out, "IDAT", z.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return bytes.toByteArray();
    }

    private static void chunk(DataOutputStream out, String name, byte[] body) throws IOException {
        byte[] n = name.getBytes("ISO-8859-1");
        out.writeInt(body.length);
        out.write(n);
        out.write(body);
        CRC32 crc = new CRC32();
        crc.update(n);
        crc.update(body);
        out.writeInt((int) crc.getValue());
    }

    private static int int32(byte[] b, int at) {
        return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255;
    }

    private static int int16(byte[] b, int at) {
        return (b[at] & 255) << 8 | b[at + 1] & 255;
    }
}
