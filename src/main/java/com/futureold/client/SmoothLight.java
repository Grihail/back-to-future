package com.futureold.client;

import net.minecraft.block.Block;
import net.minecraft.util.Facing;
import net.minecraft.world.IBlockAccess;

/** Smooth lighting of a baked model quad, like vanilla ambient occlusion. */
final class SmoothLight {

    /** The two axes along each face (down, up, north, south, west, east): x = 0, y = 1, z = 2. */
    private static final int[][] AXES = { { 0, 2 }, { 0, 2 }, { 0, 1 }, { 0, 1 }, { 2, 1 }, { 2, 1 } };

    /** Brightness and occlusion of the face's corners: (a-, b-), (a+, b-), (a-, b+), (a+, b+). */
    private final int[] light = new int[4];
    private final float[] ao = new float[4];
    private int face;

    /** Lights the face of a block at (x, y, z) looking to face; onSide: the quad is on that side of the block. */
    void face(IBlockAccess world, Block self, int x, int y, int z, int face, boolean onSide) {
        this.face = face;
        int lx = x;
        int ly = y;
        int lz = z;
        if (onSide) {
            lx += Facing.offsetsXForSide[face];
            ly += Facing.offsetsYForSide[face];
            lz += Facing.offsetsZForSide[face];
        }
        int center = self.getMixedBrightnessForBlock(world, lx, ly, lz);
        float om = world.getBlock(lx, ly, lz)
            .getAmbientOcclusionLightValue();
        int[] a = step(AXES[face][0]);
        int[] b = step(AXES[face][1]);
        for (int ia = 0; ia < 2; ia++) {
            for (int ib = 0; ib < 2; ib++) {
                int sa = ia == 0 ? -1 : 1;
                int sb = ib == 0 ? -1 : 1;
                int ax = lx + a[0] * sa;
                int ay = ly + a[1] * sa;
                int az = lz + a[2] * sa;
                int bx = lx + b[0] * sb;
                int by = ly + b[1] * sb;
                int bz = lz + b[2] * sb;
                Block ba = world.getBlock(ax, ay, az);
                Block bb = world.getBlock(bx, by, bz);
                int la = self.getMixedBrightnessForBlock(world, ax, ay, az);
                int lb = self.getMixedBrightnessForBlock(world, bx, by, bz);
                float oa = ba.getAmbientOcclusionLightValue();
                float ob = bb.getAmbientOcclusionLightValue();
                int lc;
                float oc;
                if (ba.getCanBlockGrass() || bb.getCanBlockGrass()) {
                    int cx = ax + b[0] * sb;
                    int cy = ay + b[1] * sb;
                    int cz = az + b[2] * sb;
                    lc = self.getMixedBrightnessForBlock(world, cx, cy, cz);
                    oc = world.getBlock(cx, cy, cz)
                        .getAmbientOcclusionLightValue();
                } else {
                    // Both sides closed: the corner is taken as one of them (vanilla's)
                    lc = la;
                    oc = oa;
                }
                int i = ia + ib * 2;
                this.light[i] = mix(la, lb, lc, center);
                this.ao[i] = (oa + ob + oc + om) / 4.0F;
            }
        }
    }

    private static int[] step(int axis) {
        return new int[] { axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0 };
    }

    /** Vanilla's getAoBrightness: the mean of four, a dark one (0) taken as the middle's. */
    private static int mix(int a, int b, int c, int d) {
        if (a == 0) {
            a = d;
        }
        if (b == 0) {
            b = d;
        }
        if (c == 0) {
            c = d;
        }
        return a + b + c + d >> 2 & 0xFF00FF;
    }

    /** Where a point (in the block: 0..1) lies along the face's k-th axis. */
    private float along(float px, float py, float pz, int k) {
        int axis = AXES[this.face][k];
        float p = axis == 0 ? px : axis == 1 ? py : pz;
        return Math.max(0.0F, Math.min(1.0F, p));
    }

    /** The occlusion at a point of the face. */
    float aoAt(float px, float py, float pz) {
        float u = along(px, py, pz, 0);
        float v = along(px, py, pz, 1);
        return (this.ao[0] * (1 - u) + this.ao[1] * u) * (1 - v) + (this.ao[2] * (1 - u) + this.ao[3] * u) * v;
    }

    /** The brightness at a point of the face, sky and block light blended apart. */
    int lightAt(float px, float py, float pz) {
        float u = along(px, py, pz, 0);
        float v = along(px, py, pz, 1);
        float[] w = { (1 - u) * (1 - v), u * (1 - v), (1 - u) * v, u * v };
        float sky = 0;
        float blk = 0;
        for (int i = 0; i < 4; i++) {
            sky += (this.light[i] >> 16 & 0xFF) * w[i];
            blk += (this.light[i] & 0xFF) * w[i];
        }
        return ((int) sky & 0xFF) << 16 | (int) blk & 0xFF;
    }

}
