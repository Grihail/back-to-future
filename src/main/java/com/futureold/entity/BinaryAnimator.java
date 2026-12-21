package com.futureold.entity;

import net.minecraft.util.MathHelper;

/** A 0 to 1 factor that eases up while active and down while not. */
public class BinaryAnimator {

    private final int animationLength;
    private final boolean inOutSine;
    private int ticks;
    private int ticksOld;

    /** BinaryAnimator(animationLength, EasingType.IN_OUT_SINE) when inOutSine, else LINEAR. */
    public BinaryAnimator(int animationLength, boolean inOutSine) {
        this.animationLength = animationLength;
        this.inOutSine = inOutSine;
    }

    public void tick(boolean active) {
        this.ticksOld = this.ticks;
        if (active) {
            if (this.ticks < this.animationLength) {
                this.ticks++;
            }
        } else if (this.ticks > 0) {
            this.ticks--;
        }
    }

    public float getFactor(float partialTicks) {
        float factor = (this.ticksOld + partialTicks * (this.ticks - this.ticksOld)) / this.animationLength;
        // Ease.inOutSine
        return this.inOutSine ? -(MathHelper.cos((float) Math.PI * factor) - 1.0F) / 2.0F : factor;
    }
}
