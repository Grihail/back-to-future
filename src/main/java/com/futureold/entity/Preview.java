package com.futureold.entity;

/** Mob drawn outside the world (NEI mob drops): its idle look at a given age, no world, sounds or particles. */
public interface Preview {

    /** The looks at this age (ticks; fractional, the frame's). */
    void previewAt(float ticks);
}
