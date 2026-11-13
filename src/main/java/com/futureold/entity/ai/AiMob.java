package com.futureold.entity.ai;

/** A mob run by the 26.3 AI port: its controls, goals and navigation are in its {@link MobAi}. */
public interface AiMob {

    MobAi ai();

    /** Mob.getWalkTargetValue: how much a random position is worth to it (the best of 10 tried is taken). */
    default float getWalkTargetValue(int x, int y, int z) {
        return 0.0F;
    }

    /** Mob.getMaxHeadXRot. */
    default int getMaxHeadXRot() {
        return 40;
    }

    /** Mob.getMaxHeadYRot. */
    default int getMaxHeadYRot() {
        return 75;
    }

    /**
     * The passenger steering it (Mob.getControllingPassenger); a mob that gives it steers it with its goals
     * ({@link MobAi#updateControlledVehicle}). None by default: 26.3's mobs of the port that riders steer say so.
     */
    default net.minecraft.entity.EntityLivingBase getControllingPassenger() {
        return null;
    }

    /** Mob.onPathfindingStart: before a path is looked for on land or in the air (WalkNodeEvaluator.prepare). */
    default void onPathfindingStart() {}

    /** Mob.onPathfindingDone: after it (WalkNodeEvaluator.done). */
    default void onPathfindingDone() {}

    /** Mob.getHeadRotSpeed. */
    default int getHeadRotSpeed() {
        return 10;
    }
}
