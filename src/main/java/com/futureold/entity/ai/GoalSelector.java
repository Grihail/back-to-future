package com.futureold.entity.ai;

import java.util.LinkedHashSet;
import java.util.Set;

/** 26.3's GoalSelector: stops goals that can't continue, then starts those whose controls are free. */
public class GoalSelector {

    private static final int FLAG_COUNT = 4;

    private final WrappedGoal[] lockedFlags = new WrappedGoal[FLAG_COUNT];
    private final Set<WrappedGoal> availableGoals = new LinkedHashSet<>();
    private int disabledFlags;

    public void addGoal(int priority, Goal goal) {
        this.availableGoals.add(new WrappedGoal(priority, goal));
    }

    /** Stops the goal if it runs, and takes it out. */
    public void removeGoal(Goal toRemove) {
        for (WrappedGoal goal : this.availableGoals) {
            if (goal.goal == toRemove && goal.running) {
                goal.stop();
            }
        }
        this.availableGoals.removeIf(goal -> goal.goal == toRemove);
    }

    /** removeAllGoals: those the filter takes are stopped if they run, and taken out. */
    public void removeAllGoals(java.util.function.Predicate<Goal> filter) {
        for (WrappedGoal goal : this.availableGoals) {
            if (filter.test(goal.goal) && goal.running) {
                goal.stop();
            }
        }
        this.availableGoals.removeIf(goal -> filter.test(goal.goal));
    }

    private boolean goalContainsAnyFlags(WrappedGoal goal) {
        return (goal.goal.getFlags() & this.disabledFlags) != 0;
    }

    private boolean goalCanBeReplacedForAllFlags(WrappedGoal goal) {
        int flags = goal.goal.getFlags();
        for (int i = 0; i < FLAG_COUNT; i++) {
            if ((flags & 1 << i) != 0) {
                WrappedGoal owner = this.lockedFlags[i];
                if (owner != null && !owner.canBeReplacedBy(goal)) {
                    return false;
                }
            }
        }
        return true;
    }

    public void tick() {
        for (WrappedGoal goal : this.availableGoals) {
            if (goal.running && (goalContainsAnyFlags(goal) || !goal.goal.canContinueToUse())) {
                goal.stop();
            }
        }
        for (int i = 0; i < FLAG_COUNT; i++) {
            if (this.lockedFlags[i] != null && !this.lockedFlags[i].running) {
                this.lockedFlags[i] = null;
            }
        }
        for (WrappedGoal goal : this.availableGoals) {
            if (!goal.running && !goalContainsAnyFlags(goal)
                && goalCanBeReplacedForAllFlags(goal)
                && goal.goal.canUse()) {
                int flags = goal.goal.getFlags();
                for (int i = 0; i < FLAG_COUNT; i++) {
                    if ((flags & 1 << i) != 0) {
                        if (this.lockedFlags[i] != null) {
                            this.lockedFlags[i].stop();
                        }
                        this.lockedFlags[i] = goal;
                    }
                }
                goal.start();
            }
        }
        tickRunningGoals(true);
    }

    public void tickRunningGoals(boolean forceTickAllRunningGoals) {
        for (WrappedGoal goal : this.availableGoals) {
            if (goal.running && (forceTickAllRunningGoals || goal.goal.requiresUpdateEveryTick())) {
                goal.goal.tick();
            }
        }
    }

    public void setControlFlag(int flag, boolean enabled) {
        if (enabled) {
            this.disabledFlags &= ~flag;
        } else {
            this.disabledFlags |= flag;
        }
    }

    /** Whether a goal is running. */
    public boolean isRunning(Goal goal) {
        for (WrappedGoal w : this.availableGoals) {
            if (w.goal == goal) {
                return w.running;
            }
        }
        return false;
    }

    private static final class WrappedGoal {

        final Goal goal;
        final int priority;
        boolean running;

        WrappedGoal(int priority, Goal goal) {
            this.priority = priority;
            this.goal = goal;
        }

        boolean canBeReplacedBy(WrappedGoal other) {
            return this.goal.isInterruptable() && other.priority < this.priority;
        }

        void start() {
            if (!this.running) {
                this.running = true;
                this.goal.start();
            }
        }

        void stop() {
            if (this.running) {
                this.running = false;
                this.goal.stop();
            }
        }
    }
}
