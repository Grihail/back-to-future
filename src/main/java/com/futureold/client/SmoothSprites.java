package com.futureold.client;

import net.minecraft.client.renderer.texture.TextureUtil;

import com.futureold.compat.angelica.PaddedSprites;

/** Smooth texture animations ("interpolate" in .mcmeta): each tick draws a blend of two frames. */
public final class SmoothSprites {

    /** On AnimationMetadataSection: its frames are interpolated. */
    public interface Section {

        boolean futureold$interpolated();

        void futureold$setInterpolated();
    }

    private SmoothSprites() {}

    /** The mix of two frames (each mipmap level's ARGB pixels) into out, made anew if it does not fit; returns it. */
    public static int[][] mix(int[][] from, int[][] to, float progress, int[][] out) {
        if (out == null || out.length != from.length) {
            out = new int[from.length][];
        }
        // In 1/256: a frame's channels are mixed two at a time
        int b = Math.round(progress * 256.0F);
        int a = 256 - b;
        for (int level = 0; level < from.length; level++) {
            int[] f = from[level];
            int[] t = to[level];
            int[] o = out[level];
            if (o == null || o.length != f.length) {
                o = out[level] = new int[f.length];
            }
            for (int i = 0; i < f.length; i++) {
                int p = f[i];
                int q = t[i];
                int ag = ((p >>> 8 & 0xFF00FF) * a + (q >>> 8 & 0xFF00FF) * b + 0x800080) & 0xFF00FF00;
                int rb = ((p & 0xFF00FF) * a + (q & 0xFF00FF) * b + 0x800080) >>> 8 & 0xFF00FF;
                o[i] = ag | rb;
            }
        }
        return out;
    }

    /** Draws a sprite's pixels to its place in the bound atlas. */
    public static void upload(Object sprite, int[][] pixels, int width, int height, int x, int y) {
        if (ChunkFade.angelica()) {
            PaddedSprites.upload(sprite, pixels, width, height, x, y);
        } else {
            TextureUtil.uploadTextureMipmap(pixels, width, height, x, y, false, false);
        }
    }
}
