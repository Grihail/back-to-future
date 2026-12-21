package com.futureold.entity.ai;

/** A mob run by the 26.3 AI port: its controls, goals and navigation are in its {@link MobAi}. */
public interface AiMob {

    MobAi ai();

    /** Mob.getWalkTargetValue: how much a random position is worth to it (the best of 10 tried is taken). */
    default float getWalkTargetValue(int x, int y, int z) {
        return 0.0F;
    }

    /** Whether it stands on lava like a strider. */
    default boolean standsOnLava() {
        return false;
    }

    /** Mob.getMaxHeadXRot. */
    default int getMaxHeadXRot() {
        return 40;
    }

    /** Mob.getMaxHeadYRot. */
    default int getMaxHeadYRot() {
        return 75;
    }

    /** The passenger steering it, or null. */
    default net.minecraft.entity.EntityLivingBase getControllingPassenger() {
        return null;
    }

    /** True when no mob on it steers it, so its own goals may run. */
    default boolean noController() {
        return !(((net.minecraft.entity.Entity) this).riddenByEntity instanceof net.minecraft.entity.EntityLiving);
    }

    /** Mob.getAttackBoundingBox's own change: how much less it reaches sideways (the ravager's 0.05). */
    default double attackBoxDeflate() {
        return 0.0D;
    }

    /** Mob.onPathfindingStart: before a path is looked for on land or in the air (WalkNodeEvaluator.prepare). */
    default void onPathfindingStart() {}

    /** Mob.onPathfindingDone: after it (WalkNodeEvaluator.done). */
    default void onPathfindingDone() {}

    /** Mob.getHeadRotSpeed. */
    default int getHeadRotSpeed() {
        return 10;
    }

    /** The mob's own Mob.canAttack besides Goals.canAttack's (AbstractIllager: no baby villager). */
    default boolean canAttackTarget(net.minecraft.entity.EntityLivingBase target) {
        return true;
    }

    /** Entity.considersEntityAsAlly besides teams (AbstractIllager: illager_friends, when neither has a team). */
    default boolean considersEntityAsAlly(net.minecraft.entity.Entity other) {
        return false;
    }

    /** Entity.isAlliedTo: either takes the other for an ally (teams: 1.7.10's isOnSameTeam, the caller's). */
    static boolean isAlliedTo(net.minecraft.entity.Entity a, net.minecraft.entity.Entity b) {
        return a instanceof AiMob && ((AiMob) a).considersEntityAsAlly(b)
            || b instanceof AiMob && ((AiMob) b).considersEntityAsAlly(a);
    }
}
