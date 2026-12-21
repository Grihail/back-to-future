package com.futureold.block;

/** Entity slowed by a block on its next move, or pushed back up by a shelf mushroom. */
public interface Stuck {

    /** Scales the next move by x, y, z and drops the motion, as 26.3's makeStuckInBlock. */
    void futureold$stick(double x, double y, double z);

    /** Sets the vertical motion once this move is done (it would zero it, having hit the block). */
    void futureold$bounce(double motionY);

    /** Whether this move is scaled by a block holding it (its motion dropped at its start). */
    boolean futureold$isStuck();
}
