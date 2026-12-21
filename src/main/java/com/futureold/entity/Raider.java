package com.futureold.entity;

import net.minecraft.entity.EntityLiving;

/** A raider as the raid sees it: the mod's raiders and vanilla's witch. */
public interface Raider {

    /** The mob itself. */
    default EntityLiving raiderMob() {
        return (EntityLiving) this;
    }

    Raid getCurrentRaid();

    void setCurrentRaid(Raid raid);

    int getWave();

    void setWave(int wave);

    boolean canJoinRaid();

    void setCanJoinRaid(boolean canJoinRaid);

    int getTicksOutsideRaid();

    void setTicksOutsideRaid(int ticks);

    boolean isPatrolLeader();

    void setPatrolLeader(boolean leader);

    /** canBeLeader: whether it may lead a wave (wear the raid's banner). */
    boolean canBeLeader();

    /** Mob.getNoActionTime (1.7.10's entityAge). */
    int getNoActionTime();

    void setNoActionTime(int ticks);

    /** applyRaidBuffs: what the raid gives it when it joins a wave (server). */
    void applyRaidBuffs(int wave, boolean isCaptain);

    /** Raider.hasActiveRaid: in a raid that is active. */
    default boolean hasActiveRaid() {
        Raid raid = getCurrentRaid();
        return raid != null && raid.isActive();
    }
}
