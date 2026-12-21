package com.futureold.waterlog.data;

import java.util.Arrays;
import java.util.List;

/** Whether a block's collision boxes fully close one of its faces. */
public final class FaceCoverage {

    private static final double EPS = 1.0E-4;

    private FaceCoverage() {}

    public static boolean isFull(List<double[]> boxes, int side) {
        int axis = side >> 1; // 0: y, 1: z, 2: x
        boolean positive = (side & 1) != 0;
        int normal = axis == 0 ? 1 : axis == 1 ? 2 : 0;
        int u = axis == 2 ? 2 : 0; // the two axes of the face plane
        int v = axis == 0 ? 2 : 1;
        int n = 0;
        double[][] rects = new double[boxes.size()][];
        for (double[] box : boxes) {
            boolean touches = positive ? box[normal + 3] >= 1.0 - EPS : box[normal] <= EPS;
            if (!touches) {
                continue;
            }
            double[] r = { clip(box[u]), clip(box[v]), clip(box[u + 3]), clip(box[v + 3]) };
            if (r[2] - r[0] > EPS && r[3] - r[1] > EPS) {
                rects[n++] = r;
            }
        }
        return covers(Arrays.copyOf(rects, n));
    }

    private static double clip(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    /** Whether the union of the rectangles {@code {minU, minV, maxU, maxV}} covers the unit square. */
    static boolean covers(double[][] rects) {
        if (rects.length == 0) {
            return false;
        }
        double[] us = edges(rects, 0, 2);
        double[] vs = edges(rects, 1, 3);
        for (int i = 0; i + 1 < us.length; i++) {
            double cu = (us[i] + us[i + 1]) / 2;
            for (int j = 0; j + 1 < vs.length; j++) {
                double cv = (vs[j] + vs[j + 1]) / 2;
                boolean inside = false;
                for (double[] r : rects) {
                    if (cu > r[0] && cu < r[2] && cv > r[1] && cv < r[3]) {
                        inside = true;
                        break;
                    }
                }
                if (!inside) {
                    return false;
                }
            }
        }
        return true;
    }

    private static double[] edges(double[][] rects, int lo, int hi) {
        double[] all = new double[rects.length * 2 + 2];
        int n = 0;
        all[n++] = 0.0;
        all[n++] = 1.0;
        for (double[] r : rects) {
            all[n++] = r[lo];
            all[n++] = r[hi];
        }
        Arrays.sort(all, 0, n);
        double[] out = new double[n];
        int m = 0;
        for (int i = 0; i < n; i++) {
            if (m == 0 || all[i] - out[m - 1] > EPS) {
                out[m++] = all[i];
            }
        }
        return Arrays.copyOf(out, m);
    }
}
