package com.futureold.assets;

/** A picture as 8-bit ARGB ints, row by row; never changed once made. */
public final class Pixels {

    public final int width, height;
    public final int[] argb;

    public Pixels(int width, int height, int[] argb) {
        if (width < 0 || height < 0 || argb.length != width * height) {
            throw new IllegalArgumentException(width + "x" + height + " of " + argb.length);
        }
        this.width = width;
        this.height = height;
        this.argb = argb;
    }

    public Pixels(int width, int height) {
        this(width, height, new int[width * height]);
    }

    public int get(int x, int y) {
        return argb[y * width + x];
    }
}
