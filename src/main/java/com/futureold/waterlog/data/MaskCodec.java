package com.futureold.waterlog.data;

/** Conversions of section data for the chunk NBT (which has no long arrays in 1.7.10) and for fluid key palettes. */
public final class MaskCodec {

    public static final int BIT_BYTES = SectionMask.WORDS * 8;

    private MaskCodec() {}

    /** The bit words as 512 bytes, little-endian per word. */
    public static byte[] toBytes(long[] bits) {
        byte[] out = new byte[BIT_BYTES];
        for (int w = 0; w < bits.length; w++) {
            long word = bits[w];
            for (int b = 0; b < 8; b++) {
                out[w * 8 + b] = (byte) (word >>> (b * 8));
            }
        }
        return out;
    }

    public static long[] fromBytes(byte[] bytes) {
        if (bytes.length != BIT_BYTES) {
            throw new IllegalArgumentException("Expected " + BIT_BYTES + " bytes, got " + bytes.length);
        }
        long[] bits = new long[SectionMask.WORDS];
        for (int w = 0; w < bits.length; w++) {
            long word = 0;
            for (int b = 7; b >= 0; b--) {
                word = word << 8 | bytes[w * 8 + b] & 0xFFL;
            }
            bits[w] = word;
        }
        return bits;
    }

    /** Remaps cell keys to a new palette; returns null if all became 0. */
    public static byte[] remap(long[] bits, byte[] keys, int[] map) {
        if (keys == null) {
            if (map.length == 0 || map[0] < 0) {
                java.util.Arrays.fill(bits, 0L);
                return null;
            }
            if (map[0] == 0) {
                return null;
            }
            keys = new byte[SectionMask.CELLS];
        }
        byte[] out = new byte[SectionMask.CELLS];
        boolean any = false;
        for (int i = 0; i < SectionMask.CELLS; i++) {
            if ((bits[i >>> 6] & 1L << i) == 0) {
                continue;
            }
            int stored = keys[i] & 0xFF;
            int key = stored < map.length ? map[stored] : -1;
            if (key < 0) {
                bits[i >>> 6] &= ~(1L << i);
            } else {
                out[i] = (byte) key;
                any |= key != 0;
            }
        }
        return any ? out : null;
    }
}
