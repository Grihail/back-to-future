package com.futureold.compat;

import com.futureold.entity.Elytra;
import com.futureold.entity.Riptide;
import com.grihail.modernposes.api.ModernPoses;
import com.grihail.modernposes.api.PoseSet;

/** Poses asked of Modern Poses: fall flying for elytra, spin attack for riptide. */
public final class Poses {

    private Poses() {}

    /** Call in init. */
    public static void register() {
        // 26.3's Player.getDesiredPose: swimming comes before fall flying
        ModernPoses
            .registerTrigger(p -> Elytra.isFlying(p) && !ModernPoses.isSprintSwimming(p) ? PoseSet.FALL_FLYING : null);
        // then (after swimming) the auto spin attack
        ModernPoses.registerTrigger(
            p -> Riptide.isSpinning(p) && !ModernPoses.isSprintSwimming(p) ? PoseSet.SPIN_ATTACK : null);
    }
}
