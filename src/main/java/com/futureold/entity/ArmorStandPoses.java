package com.futureold.entity;

/** Bedrock armor stand poses in order, each part's rotation in degrees (x, y, z). */
public final class ArmorStandPoses {

    public static final int COUNT = 13;

    /** Per pose: head, body, left arm, right arm, left leg, right leg. */
    private static final float[][][] POSES = {
        // default_pose
        { { 0, 0, 0 }, { 0, 0, 0 }, { -10, 0, -10 }, { -15, 0, 10 }, { -1, 0, -1 }, { 1, 0, 1 } },
        // no_pose
        { { 0, 0, 0 }, { 0, 0, 0 }, { 0, 0, 0 }, { 0, 0.01F, 0.01F }, { 0, -0.1F, -0.01F }, { 0, 0, 0 } },
        // solemn_pose
        { { 15, 0, 0 }, { 0, 0, 2 }, { -30, 15, 15 }, { -60, -20, -10 }, { -1, 0, -1 }, { 1, 0, 1 } },
        // athena_pose
        { { -5, 0, 0 }, { 0, 0, 2 }, { 10, 0, -5 }, { -60, 20, -10 }, { -3, -3, -3 }, { 3, 3, 3 } },
        // brandish_pose
        { { -15, 0, 0 }, { 0, 0, -2 }, { 20, 0, -10 }, { -110, 50, 0 }, { 5, -3, -3 }, { -5, 3, 3 } },
        // honor_pose
        { { -15, 0, 0 }, { 0, 0, 0 }, { -110, 35, 0 }, { -110, -35, 0 }, { 5, -3, -3 }, { -5, 3, 3 } },
        // entertain_pose
        { { -15, 0, 0 }, { 0, 0, 0 }, { -110, -35, 0 }, { -110, 35, 0 }, { 5, -3, -3 }, { -5, 3, 3 } },
        // salute_pose
        { { 0, 0, 0 }, { 0, 0, 0 }, { 10, 0, -5 }, { -70, -40, 0 }, { -1, 0, -1 }, { 1, 0, 1 } },
        // riposte_pose
        { { 16, 20, 0 }, { 0, 0, 0 }, { 4, 8, 237 }, { 246, 0, 89 }, { -14, -18, -16 }, { 8, 20, 4 } },
        // zombie_pose
        { { -10, 0, -5 }, { 0, 0, 0 }, { -105, 0, 0 }, { -100, 0, 0 }, { 7, 0, 0 }, { -46, 0, 0 } },
        // cancan_a_pose
        { { -5, 18, 0 }, { 0, 22, 0 }, { 8, 0, -114 }, { 0, 84, 111 }, { -111, 55, 0 }, { 0, 23, -13 } },
        // cancan_b_pose
        { { -10, -20, 0 }, { 0, -18, 0 }, { 0, 0, -112 }, { 8, 90, 111 }, { 0, 0, 13 }, { -119, -42, 0 } },
        // hero_pose
        { { -4, 67, 0 }, { 0, 8, 0 }, { 16, 32, -8 }, { -99, 63, 0 }, { 0, -75, -8 }, { 4, 63, 8 } } };

    public static final int HEAD = 0;
    public static final int BODY = 1;
    public static final int LEFT_ARM = 2;
    public static final int RIGHT_ARM = 3;
    public static final int LEFT_LEG = 4;
    public static final int RIGHT_LEG = 5;
    /** riposte_pose: its right hand's item turned round (a shield a quarter). */
    public static final int RIPOSTE = 8;

    private ArmorStandPoses() {}

    /** A part's rotation in degrees (x, y, z) in a pose. */
    public static float[] get(int pose, int part) {
        return POSES[pose >= 0 && pose < COUNT ? pose : 0][part];
    }

    /** The pose a redstone signal sets: 0 and 1 the default, 2 to 13 the others, more the last. */
    public static int forSignal(int power) {
        return power <= 1 ? 0 : Math.min(power - 1, COUNT - 1);
    }
}
