package com.futureold.entity.ai.brain;

import java.util.Map;
import java.util.Set;

import net.minecraft.entity.EntityCreature;
import net.minecraft.world.World;

/** Brain behavior: starts when its memories and conditions are met, runs for a random time, then stops. */
public abstract class Behavior<E extends EntityCreature> implements BehaviorControl<E> {

    public static final int DEFAULT_DURATION = 60;

    protected final Map<Memory<?>, Memory.Status> entryCondition;
    private Status status = Status.STOPPED;
    private long endTimestamp;
    private final int minDuration;
    private final int maxDuration;

    public Behavior(Map<Memory<?>, Memory.Status> entryCondition) {
        this(entryCondition, DEFAULT_DURATION);
    }

    public Behavior(Map<Memory<?>, Memory.Status> entryCondition, int timeOutDuration) {
        this(entryCondition, timeOutDuration, timeOutDuration);
    }

    public Behavior(Map<Memory<?>, Memory.Status> entryCondition, int minDuration, int maxDuration) {
        this.minDuration = minDuration;
        this.maxDuration = maxDuration;
        this.entryCondition = entryCondition;
    }

    @Override
    public Status getStatus() {
        return this.status;
    }

    @Override
    public Set<Memory<?>> getRequiredMemories() {
        return this.entryCondition.keySet();
    }

    @Override
    public final boolean tryStart(World level, E body, long timestamp) {
        if (hasRequiredMemories(body) && checkExtraStartConditions(level, body)) {
            this.status = Status.RUNNING;
            int duration = this.minDuration + level.rand.nextInt(this.maxDuration + 1 - this.minDuration);
            this.endTimestamp = timestamp + duration;
            start(level, body, timestamp);
            return true;
        }
        return false;
    }

    protected void start(World level, E body, long timestamp) {}

    @Override
    public final void tickOrStop(World level, E body, long timestamp) {
        if (!timedOut(timestamp) && canStillUse(level, body, timestamp)) {
            tick(level, body, timestamp);
        } else {
            doStop(level, body, timestamp);
        }
    }

    protected void tick(World level, E body, long timestamp) {}

    @Override
    public final void doStop(World level, E body, long timestamp) {
        this.status = Status.STOPPED;
        stop(level, body, timestamp);
    }

    protected void stop(World level, E body, long timestamp) {}

    protected boolean canStillUse(World level, E body, long timestamp) {
        return false;
    }

    protected boolean timedOut(long timestamp) {
        return timestamp > this.endTimestamp;
    }

    protected boolean checkExtraStartConditions(World level, E body) {
        return true;
    }

    protected boolean hasRequiredMemories(E body) {
        Brain<?> brain = Brain.of(body);
        for (Map.Entry<Memory<?>, Memory.Status> entry : this.entryCondition.entrySet()) {
            if (!brain.checkMemory(entry.getKey(), entry.getValue())) {
                return false;
            }
        }
        return true;
    }
}
