package com.futureold.entity.ai;

/** AI goal with the controls it takes; ticks every other tick unless it needs every one. */
public abstract class Goal {

    public static final int MOVE = 1;
    public static final int LOOK = 2;
    public static final int JUMP = 4;
    public static final int TARGET = 8;

    private int flags;

    public abstract boolean canUse();

    public boolean canContinueToUse() {
        return canUse();
    }

    public boolean isInterruptable() {
        return true;
    }

    public void start() {}

    public void stop() {}

    public boolean requiresUpdateEveryTick() {
        return false;
    }

    public void tick() {}

    public void setFlags(int flags) {
        this.flags = flags;
    }

    public int getFlags() {
        return this.flags;
    }

    protected int adjustedTickDelay(int ticks) {
        return requiresUpdateEveryTick() ? ticks : reducedTickDelay(ticks);
    }

    /** Mth.positiveCeilDiv(ticks, 2). */
    protected static int reducedTickDelay(int ticks) {
        return -Math.floorDiv(-ticks, 2);
    }
}
