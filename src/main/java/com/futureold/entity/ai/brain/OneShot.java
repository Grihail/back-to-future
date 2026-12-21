package com.futureold.entity.ai.brain;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.EntityCreature;
import net.minecraft.world.World;

/** One-shot behavior: checks its memories, then runs its trigger. */
public abstract class OneShot<E extends EntityCreature> implements BehaviorControl<E> {

    /** The trigger of a OneShot (BehaviorBuilder's). */
    public interface Trigger<E extends EntityCreature> {

        boolean trigger(World level, E body, long timestamp);
    }

    private Status status = Status.STOPPED;
    private final Map<Memory<?>, Memory.Status> memories;

    protected OneShot(Map<Memory<?>, Memory.Status> memories) {
        this.memories = memories;
    }

    /** BehaviorBuilder.create of these memories and this trigger. */
    public static <E extends EntityCreature> OneShot<E> create(Map<Memory<?>, Memory.Status> memories,
        Trigger<? super E> trigger) {
        return new OneShot<E>(memories) {

            @Override
            protected boolean trigger(World level, E body, long timestamp) {
                return trigger.trigger(level, body, timestamp);
            }
        };
    }

    /** BehaviorBuilder.triggerIf: one with no memories, true when the test is. */
    public static <E extends EntityCreature> OneShot<E> triggerIf(java.util.function.Predicate<E> test) {
        return create(Collections.emptyMap(), (OneShot.Trigger<E>) (level, body, timestamp) -> test.test(body));
    }

    /** Runs the behavior only when the test passes. */
    public static <E extends EntityCreature> OneShot<E> triggerIf(java.util.function.Predicate<E> test,
        OneShot<? super E> behavior) {
        return new OneShot<E>(behavior.memories) {

            @Override
            protected boolean trigger(World level, E body, long timestamp) {
                return test.test(body) && behavior.trigger(level, body, timestamp);
            }
        };
    }

    protected abstract boolean trigger(World level, E body, long timestamp);

    /** The trigger as BehaviorBuilder's runs it in a gate (TriggerGate): its memories' terms, then the trigger. */
    final boolean checkAndTrigger(World level, E body, long timestamp) {
        Brain<?> brain = Brain.of(body);
        for (Map.Entry<Memory<?>, Memory.Status> e : this.memories.entrySet()) {
            if (!brain.checkMemory(e.getKey(), e.getValue())) {
                return false;
            }
        }
        return trigger(level, body, timestamp);
    }

    /** BehaviorBuilder.sequence: both memories' terms, the first trigger, then the second. */
    public static <E extends EntityCreature> OneShot<E> sequence(OneShot<? super E> first, OneShot<? super E> second) {
        Map<Memory<?>, Memory.Status> m = new java.util.LinkedHashMap<>(first.memories);
        m.putAll(second.memories);
        return new OneShot<E>(m) {

            @Override
            @SuppressWarnings("unchecked")
            protected boolean trigger(World level, E body, long timestamp) {
                return ((OneShot<E>) first).trigger(level, body, timestamp)
                    && ((OneShot<E>) second).trigger(level, body, timestamp);
            }
        };
    }

    @Override
    public final Status getStatus() {
        return this.status;
    }

    @Override
    public Set<Memory<?>> getRequiredMemories() {
        return new LinkedHashSet<>(this.memories.keySet());
    }

    @Override
    public final boolean tryStart(World level, E body, long timestamp) {
        Brain<?> brain = Brain.of(body);
        for (Map.Entry<Memory<?>, Memory.Status> e : this.memories.entrySet()) {
            if (!brain.checkMemory(e.getKey(), e.getValue())) {
                return false;
            }
        }
        if (trigger(level, body, timestamp)) {
            this.status = Status.RUNNING;
            return true;
        }
        return false;
    }

    @Override
    public final void tickOrStop(World level, E body, long timestamp) {
        doStop(level, body, timestamp);
    }

    @Override
    public final void doStop(World level, E body, long timestamp) {
        this.status = Status.STOPPED;
    }
}
