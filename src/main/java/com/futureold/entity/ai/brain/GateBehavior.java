package com.futureold.entity.ai.brain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import net.minecraft.entity.EntityCreature;
import net.minecraft.world.World;

/** Behaviors behind one memory condition, running one or all in order or shuffled. */
public class GateBehavior<E extends EntityCreature> implements BehaviorControl<E> {

    public enum OrderPolicy {
        ORDERED,
        SHUFFLED
    }

    public enum RunningPolicy {
        RUN_ONE,
        TRY_ALL
    }

    private final Map<Memory<?>, Memory.Status> entryCondition;
    private final Set<Memory<?>> exitErasedMemories;
    private final OrderPolicy orderPolicy;
    private final RunningPolicy runningPolicy;
    private final List<Entry<E>> behaviors = new ArrayList<>();
    /** ShufflingList's own random. */
    private final Random random = new Random();
    private Status status = Status.STOPPED;

    /** A behavior and its weight (ShufflingList.WeightedEntry). */
    private static final class Entry<E extends EntityCreature> {

        final BehaviorControl<? super E> behavior;
        final int weight;
        double randWeight;

        Entry(BehaviorControl<? super E> behavior, int weight) {
            this.behavior = behavior;
            this.weight = weight;
        }
    }

    public GateBehavior(Map<Memory<?>, Memory.Status> entryCondition, Set<Memory<?>> exitErasedMemories,
        OrderPolicy orderPolicy, RunningPolicy runningPolicy, Object... behaviorsAndWeights) {
        this.entryCondition = entryCondition;
        this.exitErasedMemories = exitErasedMemories;
        this.orderPolicy = orderPolicy;
        this.runningPolicy = runningPolicy;
        for (int i = 0; i < behaviorsAndWeights.length; i += 2) {
            @SuppressWarnings("unchecked")
            BehaviorControl<? super E> b = (BehaviorControl<? super E>) behaviorsAndWeights[i];
            this.behaviors.add(new Entry<>(b, (Integer) behaviorsAndWeights[i + 1]));
        }
    }

    /** RunOne: shuffled, the first that starts; behaviors and weights in turn. */
    public static <E extends EntityCreature> GateBehavior<E> runOne(Map<Memory<?>, Memory.Status> entryCondition,
        Object... behaviorsAndWeights) {
        return new GateBehavior<>(
            entryCondition,
            Collections.emptySet(),
            OrderPolicy.SHUFFLED,
            RunningPolicy.RUN_ONE,
            behaviorsAndWeights);
    }

    @Override
    public Status getStatus() {
        return this.status;
    }

    @Override
    public Set<Memory<?>> getRequiredMemories() {
        Set<Memory<?>> memories = new HashSet<>(this.entryCondition.keySet());
        for (Entry<E> e : this.behaviors) {
            memories.addAll(e.behavior.getRequiredMemories());
        }
        return memories;
    }

    @Override
    @SuppressWarnings("unchecked")
    public final boolean tryStart(World level, E body, long timestamp) {
        Brain<?> brain = Brain.of(body);
        for (Map.Entry<Memory<?>, Memory.Status> e : this.entryCondition.entrySet()) {
            if (!brain.checkMemory(e.getKey(), e.getValue())) {
                return false;
            }
        }
        this.status = Status.RUNNING;
        if (this.orderPolicy == OrderPolicy.SHUFFLED) {
            // ShufflingList.shuffle: -random^(1/weight), sorted
            for (Entry<E> e : this.behaviors) {
                e.randWeight = -Math.pow(this.random.nextFloat(), 1.0F / e.weight);
            }
            this.behaviors.sort(Comparator.comparingDouble(e -> e.randWeight));
        }
        for (Entry<E> e : this.behaviors) {
            BehaviorControl<E> b = (BehaviorControl<E>) e.behavior;
            if (b.getStatus() == Status.STOPPED && b.tryStart(level, body, timestamp)
                && this.runningPolicy == RunningPolicy.RUN_ONE) {
                break;
            }
        }
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public final void tickOrStop(World level, E body, long timestamp) {
        boolean running = false;
        for (Entry<E> e : this.behaviors) {
            BehaviorControl<E> b = (BehaviorControl<E>) e.behavior;
            if (b.getStatus() == Status.RUNNING) {
                b.tickOrStop(level, body, timestamp);
            }
        }
        for (Entry<E> e : this.behaviors) {
            running |= e.behavior.getStatus() == Status.RUNNING;
        }
        if (!running) {
            doStop(level, body, timestamp);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public final void doStop(World level, E body, long timestamp) {
        this.status = Status.STOPPED;
        for (Entry<E> e : this.behaviors) {
            BehaviorControl<E> b = (BehaviorControl<E>) e.behavior;
            if (b.getStatus() == Status.RUNNING) {
                b.doStop(level, body, timestamp);
            }
        }
        Brain<?> brain = Brain.of(body);
        for (Memory<?> m : this.exitErasedMemories) {
            brain.eraseMemory(m);
        }
    }
}
