package com.futureold.client.menu;

import java.util.ArrayList;
import java.util.List;

/**
 * 26.4's keyboard focus between a screen's elements (ContainerEventHandler.handleTabNavigation and
 * handleArrowNavigation, with ScreenRectangle's bounds), over the rectangles {x, y, w, h} of the elements in the
 * screen's order and whether each can take the focus now (AbstractWidget.nextFocusPath: visible and active). Tab goes
 * to the next that can, Shift+Tab to the one before, round (Screen clears the focus and starts again). An arrow looks
 * from the focused element's edge (ScreenRectangle.getBorder: the line of pixels just past it; without a focus, past
 * the screen's opposite edge) first at those that overlap it across the arrow and lie after it, nearest first and then
 * the leftmost (topmost for left and right), then at any whose near side lies after it, by the distance between the
 * sides' middles; none: the focus stays.
 */
final class Navigation26 {

    static final int UP = 0, DOWN = 1, LEFT = 2, RIGHT = 3;

    private Navigation26() {}

    /** The next element that can take the focus after {@code current} (-1: none yet), backwards with Shift; or -1. */
    static int tab(boolean[] can, int current, boolean back) {
        int n = can.length;
        for (int step = 1; step <= n; step++) {
            int i = current < 0 ? (back ? n - step : step - 1) : Math.floorMod(current + (back ? -step : step), n);
            if (can[i]) {
                return i;
            }
        }
        return -1;
    }

    /** The element an arrow moves the focus to from {@code focused} (-1: none) on a screen of width by height; or -1. */
    static int arrow(List<int[]> rects, boolean[] can, int focused, int dir, int width, int height) {
        int[] from = focused < 0 ? border(new int[] { 0, 0, width, height }, opposite(dir))
            : border(rects.get(focused), dir);
        int i = inDirection(rects, can, from, dir, focused);
        return i >= 0 ? i : vaguelyInDirection(rects, can, from, dir, focused);
    }

    /** nextFocusPathInDirection */
    private static int inDirection(List<int[]> rects, boolean[] can, int[] from, int dir, int excluded) {
        boolean vertical = dir == UP || dir == DOWN;
        int opposite = opposite(dir);
        // positiveDirectionOtherAxis.getOpposite(): the left edge across up and down, the top one across left and right
        int across = vertical ? LEFT : UP;
        int firstBound = bound(from, opposite);
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < rects.size(); i++) {
            int[] r = rects.get(i);
            if (i == excluded || !overlaps(r, from, !vertical)) {
                continue;
            }
            int childFirst = bound(r, opposite);
            if (after(dir, childFirst, firstBound)
                || childFirst == firstBound && after(dir, bound(r, dir), bound(from, dir))) {
                found.add(i);
            }
        }
        found.sort((a, b) -> {
            int ba = bound(rects.get(a), opposite), bb = bound(rects.get(b), opposite);
            if (ba != bb) {
                return before(dir, ba, bb) ? -1 : 1;
            }
            return Integer.compare(bound(rects.get(a), across), bound(rects.get(b), across));
        });
        for (int i : found) {
            if (can[i]) {
                return i;
            }
        }
        return -1;
    }

    /** nextFocusPathVaguelyInDirection */
    private static int vaguelyInDirection(List<int[]> rects, boolean[] can, int[] from, int dir, int excluded) {
        boolean vertical = dir == UP || dir == DOWN;
        int opposite = opposite(dir);
        int side = bound(from, dir), middle = vertical ? centerX(from) : centerY(from);
        List<long[]> found = new ArrayList<>();
        for (int i = 0; i < rects.size(); i++) {
            if (i == excluded) {
                continue;
            }
            int[] r = rects.get(i);
            int childSide = bound(r, opposite), childMiddle = vertical ? centerX(r) : centerY(r);
            if (after(dir, childSide, side)) {
                long d1 = childSide - side, d2 = childMiddle - middle;
                found.add(new long[] { i, d1 * d1 + d2 * d2 });
            }
        }
        found.sort((a, b) -> Long.compare(a[1], b[1]));
        for (long[] f : found) {
            if (can[(int) f[0]]) {
                return (int) f[0];
            }
        }
        return -1;
    }

    private static int opposite(int dir) {
        return dir == UP ? DOWN : dir == DOWN ? UP : dir == LEFT ? RIGHT : LEFT;
    }

    /** ScreenDirection.isAfter: further in the direction. */
    private static boolean after(int dir, int a, int b) {
        return dir == DOWN || dir == RIGHT ? a > b : b > a;
    }

    private static boolean before(int dir, int a, int b) {
        return dir == DOWN || dir == RIGHT ? a < b : b < a;
    }

    /** ScreenRectangle.getBoundInDirection: the last pixel on that side. */
    private static int bound(int[] r, int dir) {
        switch (dir) {
            case UP:
                return r[1];
            case DOWN:
                return r[1] + r[3] - 1;
            case LEFT:
                return r[0];
            default:
                return r[0] + r[2] - 1;
        }
    }

    /** ScreenRectangle.getBorder: the line of pixels just past that side. */
    private static int[] border(int[] r, int dir) {
        switch (dir) {
            case UP:
                return new int[] { r[0], r[1] - 1, r[2], 1 };
            case DOWN:
                return new int[] { r[0], r[1] + r[3], r[2], 1 };
            case LEFT:
                return new int[] { r[0] - 1, r[1], 1, r[3] };
            default:
                return new int[] { r[0] + r[2], r[1], 1, r[3] };
        }
    }

    /** ScreenRectangle.overlapsInAxis, across (horizontal) or along (vertical) the screen. */
    private static boolean overlaps(int[] a, int[] b, boolean horizontal) {
        return horizontal ? Math.max(a[0], b[0]) <= Math.min(a[0] + a[2] - 1, b[0] + b[2] - 1)
            : Math.max(a[1], b[1]) <= Math.min(a[1] + a[3] - 1, b[1] + b[3] - 1);
    }

    private static int centerX(int[] r) {
        return (r[0] + r[2] - 1 + r[0]) / 2;
    }

    private static int centerY(int[] r) {
        return (r[1] + r[3] - 1 + r[1]) / 2;
    }
}
